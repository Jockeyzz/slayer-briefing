package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.advice.AdviceWarning.Kind;
import com.slayercompanion.advice.TaskItemStatus.Status;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.KonarArea;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.MasterInfo;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskInfo;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.gear.ExcludedItem;
import com.slayercompanion.gear.GearConstraints;
import com.slayercompanion.gear.GearOptimizer;
import com.slayercompanion.gear.GearRequest;
import com.slayercompanion.gear.GearResult;
import com.slayercompanion.gear.RequiredItems;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.location.LocationAdvice;
import com.slayercompanion.location.LocationAdvisor;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.location.LocationOptions;
import com.slayercompanion.location.LocationRequest;
import com.slayercompanion.location.RouteOption;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.requirement.RequirementContext;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementStatus;
import com.slayercompanion.task.SlayerTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * Builds the one immutable {@link TaskAdvice} the UI renders, from the task, the player and their items. Pure: no
 * client access, safe to run on an executor; build one service per loaded {@link GameData} (the optimiser keeps
 * per-data indexes).
 *
 * <p>Order: location first (it decides which monster variant is fought and whether the slayer helmet applies),
 * then the task's item needs (worn protection becomes a gear constraint), then gear, then the inventory list.
 */
public final class AdviceService
{
	private final GameData data;
	private final GearOptimizer optimizer;
	private final LocationAdvisor locations;
	private final InventoryAdvisor inventory;

	public AdviceService(GameData data)
	{
		this.data = data;
		this.optimizer = new GearOptimizer(data);
		this.locations = new LocationAdvisor(data);
		this.inventory = new InventoryAdvisor(data);
	}

	public TaskAdvice build(SlayerTask task, PlayerProfile profile, OwnedItems owned, AdviceOptions options)
	{
		return build(task, profile, owned, options, () -> false);
	}

	/** As {@link #build(SlayerTask, PlayerProfile, OwnedItems, AdviceOptions)}; throws CancellationException. */
	public TaskAdvice build(SlayerTask task, PlayerProfile profile, OwnedItems owned, AdviceOptions options,
		BooleanSupplier cancelled)
	{
		List<AdviceWarning> warnings = new ArrayList<>();
		if (!owned.isBankKnown())
		{
			warnings.add(new AdviceWarning(Kind.BANK_NEVER_SCANNED,
				"Bank not scanned yet: open your bank once so gear and items include it"));
		}
		if (!task.getDefinition().isPresent())
		{
			warnings.add(0, new AdviceWarning(Kind.UNKNOWN_TASK,
				"No data for this task (" + task.getName() + "); the plugin's data may be out of date"));
			return TaskAdvice.builder().header(header(task, Optional.empty(), Optional.empty()))
				.warnings(ImmutableList.copyOf(warnings)).ironman(options.isIronman()).build();
		}
		SlayerTaskDef def = task.getDefinition().get();
		RequirementContext ctx = new RequirementContext(profile, owned, options.getAssumptions(), data.runeSupply());

		LocationAdvice locationAdvice = locations.advise(new LocationRequest(def.getKey(), task.getKonarAreaId(),
			task.getMaster(), ctx, new LocationOptions(options.isAllowWilderness(),
			// Rank cannon/burst spots first only when the player could actually use one there.
			options.isCannonAllowed() && inventory.canCannon(ctx),
			options.isBurstingAllowed() && inventory.burstSpell(ctx).isPresent())));
		Optional<LocationOption> chosen = choose(locationAdvice);
		if (!chosen.isPresent())
		{
			chosen = walkable(locationAdvice, ctx, options, task);
		}
		ImmutableList<String> caveats = chosen.filter(o -> o.getReach() != LocationOption.Reach.REACHABLE)
			.map(LocationOption::getMissing).orElse(ImmutableList.of());
		Optional<RouteOption> route = chosen.flatMap(LocationOption::getBestRoute)
			.filter(r -> r.getAccess().getStatus() != RequirementStatus.UNMET);
		locationWarnings(locationAdvice, chosen, caveats, entryCaveats(chosen, ctx), warnings);

		Optional<Monster> monster = targetMonster(def, chosen.map(LocationOption::getLocation));
		if (!monster.isPresent())
		{
			warnings.add(new AdviceWarning(Kind.NO_MONSTER, "No monster data for this task"));
			LocationChoice choice = new LocationChoice(locationAdvice, chosen, route, caveats, false, false);
			return TaskAdvice.builder().header(header(task, Optional.of(def), Optional.empty()))
				.location(Optional.of(choice)).warnings(ImmutableList.copyOf(warnings)).ironman(options.isIronman())
				.pathTargets(PathTargets.from(Optional.of(choice), ImmutableList.of()))
				.build();
		}
		Monster target = monster.get();
		Optional<TaskInfo> info = data.taskInfo(def.getKey());
		ImmutableList<TaskItem> needs = info.map(i -> i.getItems().stream().filter(it -> it.appliesTo(target.getKey()))
			.collect(ImmutableList.toImmutableList())).orElse(ImmutableList.of());

		// Worn protection the player owns becomes a hard gear constraint; protection satisfied by a carried item
		// alone (super antifire) or by an exemption needs none.
		List<RequiredItems> required = new ArrayList<>();
		for (TaskItem need : needs)
		{
			if (need.getRole() == TaskItem.Role.PROTECTION && !exempt(need, ctx) && !ownsAny(owned, need.getCarriedItemIds())
				&& ownsAny(owned, need.getWornItemIds()))
			{
				required.add(new RequiredItems(ImmutableSet.copyOf(need.getWornItemIds()), need.getLabel()));
			}
		}
		boolean onTask = onTask(task, chosen);
		GearRequest gearRequest = GearRequest.builder().owned(owned).profile(profile).monster(target).onTask(onTask)
			.assumptions(options.getCombat())
			.constraints(GearConstraints.builder().required(ImmutableList.copyOf(required)).build())
			.options(options.getGear().toBuilder()
				.allowMultiTargetSpells(options.getGear().isAllowMultiTargetSpells() && options.isBurstingAllowed())
				.build())
			.build();
		GearResult gear = optimizer.optimise(gearRequest, cancelled);
		ImmutableList<TaskItemStatus> statuses = statuses(needs, ctx, gear);
		gearWarnings(gear, statuses, warnings);

		InventoryAdvisor.Result inv = inventory.advise(InventoryAdvisor.Inputs.builder().context(ctx).monster(target)
			.taskItems(statuses).location(chosen).route(route).loadout(gear.getBest()).options(options).boss(def.isBoss()).build());
		LocationChoice choice = new LocationChoice(locationAdvice, chosen, route, caveats, inv.isCannonSuggested(),
			inv.isBurstSuggested());
		return TaskAdvice.builder()
			.header(header(task, Optional.of(def), Optional.of(target)))
			.monster(Optional.of(target))
			.threat(Optional.of(ThreatAnalyzer.analyze(target)))
			.weakness(Optional.of(WeaknessAnalyzer.analyze(target)))
			.gear(Optional.of(new GearAdvice(gear, options.getCombat(), onTask)))
			.location(Optional.of(choice))
			.taskItems(statuses)
			.inventory(inv.getItems())
			.tips(info.map(TaskInfo::getNotes).orElse(ImmutableList.of()))
			.warnings(ImmutableList.copyOf(warnings))
			.ironman(options.isIronman())
			.pathTargets(PathTargets.from(Optional.of(choice), statuses))
			.build();
	}

	/** The best REACHABLE location, else the first UNCERTAIN one (its caveats are shown with it). */
	static Optional<LocationOption> choose(LocationAdvice advice)
	{
		Optional<LocationOption> best = advice.best();
		return best.isPresent() ? best : advice.getReachable().stream().findFirst();
	}

	/**
	 * When nothing is reachable, a location whose own access requirements the player does not fail but none of whose
	 * curated routes they can use: they can still get there another way (walking), which beats showing no
	 * location. Locations the master's or the config's Wilderness rule excludes are never picked.
	 */
	private static Optional<LocationOption> walkable(LocationAdvice advice, RequirementContext ctx,
		AdviceOptions options, SlayerTask task)
	{
		boolean krystilia = task.getMaster().map(m -> m == SlayerMaster.KRYSTILIA).orElse(false);
		return advice.getUnreachable().stream()
			.filter(o -> krystilia ? o.getLocation().isWilderness()
				: !o.getLocation().isWilderness() || options.isAllowWilderness())
			.filter(o -> RequirementEvaluator.all(o.getLocation().getRequirements(), ctx).getStatus()
				!= RequirementStatus.UNMET)
			.findFirst();
	}

	/**
	 * The monster variant to advise on: the task's representative when it spawns at the chosen location, else the
	 * location's first monster, else the representative.
	 */
	Optional<Monster> targetMonster(SlayerTaskDef def, Optional<Location> location)
	{
		Optional<String> rep = def.getRepresentativeKey();
		if (location.isPresent() && !location.get().getMonsterKeys().isEmpty())
		{
			List<String> keys = location.get().getMonsterKeys();
			String key = rep.filter(keys::contains).orElse(keys.get(0));
			Optional<Monster> m = data.monster(key);
			if (m.isPresent())
			{
				return m;
			}
		}
		return data.representative(def);
	}

	/** The slayer helmet bonus needs the task to count: a Konar task outside her area does not (wiki Slayer_helmet). */
	private static boolean onTask(SlayerTask task, Optional<LocationOption> chosen)
	{
		if (!task.getKonarAreaId().isPresent() || !chosen.isPresent())
		{
			return true;
		}
		OptionalInt area = chosen.get().getLocation().getKonarAreaId();
		return area.isPresent() && area.getAsInt() == task.getKonarAreaId().getAsInt();
	}

	private static boolean exempt(TaskItem need, RequirementContext ctx)
	{
		return need.getExemptBy().map(r -> RequirementEvaluator.evaluate(r, ctx).isMet()).orElse(false);
	}

	private static boolean ownsAny(OwnedItems owned, List<Integer> ids)
	{
		return owned.ownsAny(ids);
	}

	private static Optional<Integer> firstOwned(OwnedItems owned, List<Integer> ids)
	{
		return ids.stream().filter(owned::owns).findFirst();
	}

	private static ImmutableList<TaskItemStatus> statuses(List<TaskItem> needs, RequirementContext ctx, GearResult gear)
	{
		OwnedItems owned = ctx.getOwned();
		ImmutableList.Builder<TaskItemStatus> out = ImmutableList.builder();
		for (TaskItem need : needs)
		{
			if (exempt(need, ctx))
			{
				out.add(new TaskItemStatus(need, Status.EXEMPT, Optional.empty()));
				continue;
			}
			switch (need.getRole())
			{
				case WEAPON:
					out.add(new TaskItemStatus(need, gear.getBest().isPresent() ? Status.SATISFIED : Status.MISSING,
						gear.getBest().flatMap(b -> b.getLoadout().weapon()).map(EquipmentItem::getId)));
					break;
				case PROTECTION:
				{
					Optional<Integer> carried = firstOwned(owned, need.getCarriedItemIds());
					if (carried.isPresent())
					{
						out.add(new TaskItemStatus(need, Status.CARRIED, carried));
						break;
					}
					// With a loadout, the constraint put a worn option in it unless none can be worn (levels, quests).
					// Without one there is no gear to check, so owning an option is all that can be said.
					Optional<Integer> worn = gear.getBest().isPresent()
						? gear.getBest().get().getLoadout().getItems().values().stream().map(EquipmentItem::getId)
							.filter(need.getWornItemIds()::contains).findFirst()
						: firstOwned(owned, need.getWornItemIds());
					out.add(worn.isPresent() ? new TaskItemStatus(need, Status.WORN, worn)
						: new TaskItemStatus(need, Status.MISSING, Optional.empty()));
					break;
				}
				default:
				{
					Optional<Integer> have = firstOwned(owned, need.getCarriedItemIds());
					if (!have.isPresent())
					{
						have = firstOwned(owned, need.getWornItemIds());
					}
					out.add(new TaskItemStatus(need, have.isPresent() ? Status.CARRIED : Status.MISSING, have));
					break;
				}
			}
		}
		return out.build();
	}

	/** The caveats about entering the location itself (as opposed to getting there), e.g. partial quest progress. */
	private static List<String> entryCaveats(Optional<LocationOption> chosen, RequirementContext ctx)
	{
		return chosen.filter(o -> o.getReach() != LocationOption.Reach.REACHABLE)
			.map(o -> RequirementEvaluator.all(o.getLocation().getRequirements(), ctx).getReasons())
			.orElse(ImmutableList.of());
	}

	private static void locationWarnings(LocationAdvice advice, Optional<LocationOption> chosen,
		ImmutableList<String> caveats, List<String> entry, List<AdviceWarning> warnings)
	{
		if (!chosen.isPresent())
		{
			String why = advice.getUnreachable().isEmpty() ? String.join("; ", advice.getNotes())
				: advice.getUnreachable().get(0).getLocation().getName() + ": "
					+ String.join("; ", advice.getUnreachable().get(0).getMissing());
			warnings.add(new AdviceWarning(Kind.NO_LOCATION, "No reachable location" + (why.isEmpty() ? "" : " (" + why + ")")));
		}
		else if (chosen.get().getReach() == LocationOption.Reach.UNREACHABLE)
		{
			// Entry caveats (could not be checked; failed ones exclude the location) are not transport: say them apart.
			List<String> transport = caveats.stream().filter(c -> !entry.contains(c)).collect(Collectors.toList());
			warnings.add(new AdviceWarning(Kind.NO_ROUTE, "No listed teleport or transport you can use"
				+ (transport.isEmpty() ? "" : ": " + String.join("; ", transport))));
			if (!entry.isEmpty())
			{
				warnings.add(new AdviceWarning(Kind.LOCATION_UNCERTAIN, "Could not check entry: "
					+ String.join("; ", entry)));
			}
		}
		else if (!caveats.isEmpty())
		{
			warnings.add(new AdviceWarning(Kind.LOCATION_UNCERTAIN, "Could not check: " + String.join("; ", caveats)));
		}
	}

	private static void gearWarnings(GearResult gear, List<TaskItemStatus> statuses, List<AdviceWarning> warnings)
	{
		for (TaskItemStatus s : statuses)
		{
			if (s.isMissing() && s.getItem().isMandatory() && s.getItem().getRole() != TaskItem.Role.WEAPON)
			{
				warnings.add(new AdviceWarning(Kind.MANDATORY_ITEM_MISSING, "Missing: " + s.getItem().getLabel()
					+ " (" + s.getItem().getReason() + ")"));
			}
		}
		if (!gear.getBest().isPresent())
		{
			warnings.add(new AdviceWarning(Kind.NO_LOADOUT, statuses.stream()
				.filter(s -> s.getItem().getRole() == TaskItem.Role.WEAPON).findFirst()
				.map(s -> "Nothing you own can damage it: needs " + s.getItem().getLabel())
				.orElse("Nothing you own can damage it")));
		}
		List<ExcludedItem> unknown = gear.getExcluded().stream()
			.filter(e -> e.getReason() == ExcludedItem.Reason.UNKNOWN_REQUIREMENTS).collect(Collectors.toList());
		if (!unknown.isEmpty())
		{
			warnings.add(new AdviceWarning(Kind.ITEMS_SKIPPED, unknown.size() + " owned item"
				+ (unknown.size() == 1 ? "" : "s") + " skipped, requirements unknown (e.g. " + unknown.get(0).getName()
				+ ")"));
		}
	}

	private TaskHeader header(SlayerTask task, Optional<SlayerTaskDef> def, Optional<Monster> monster)
	{
		Optional<String> masterName = task.getMaster().flatMap(data::master).map(MasterInfo::getDisplayName);
		Optional<String> area = task.getKonarAreaId().isPresent()
			? data.konarArea(task.getKonarAreaId().getAsInt()).map(KonarArea::getName) : Optional.empty();
		return new TaskHeader(task.getKey(), task.getName(), task.getRemaining(), task.getInitialAmount(),
			task.getMaster(), masterName, area, def.map(SlayerTaskDef::isBoss).orElse(false),
			def.isPresent() ? OptionalInt.of(def.get().getSlayerLevel()) : OptionalInt.empty(),
			monster.isPresent() ? OptionalInt.of(monster.get().getCombatLevel()) : OptionalInt.empty());
	}
}
