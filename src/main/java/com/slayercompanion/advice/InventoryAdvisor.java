package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.advice.InventoryItem.Category;
import com.slayercompanion.advice.InventoryItem.Ownership;
import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.combat.Potion;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Poison;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.Supply;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.data.TravelMethod;
import com.slayercompanion.data.TriState;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.RequirementType;
import com.slayercompanion.data.requirement.RunesRequirement;
import com.slayercompanion.gear.StyleLoadout;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.location.RouteOption;
import com.slayercompanion.requirement.RequirementContext;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import net.runelite.api.Skill;

/**
 * The "what to bring" list, in this order: the task's mandatory items (missing ones included, marked missing),
 * items the chosen location and route need, a poison or venom cure when the monster poisons and the recommended
 * gear gives no immunity, the recommended loadout's ammunition and spell runes, cannon and burst supplies (only
 * when allowed, owned and possible at the location), optional extras, the potions the DPS assumes (config) for the
 * recommended style, and a generic food reminder. Pure.
 */
public final class InventoryAdvisor
{
	static final String FOOD = "Food";
	/** The skills whose boosts change each style's DPS. */
	private static final ImmutableMap<CombatStyle, ImmutableSet<Skill>> STYLE_SKILLS = ImmutableMap.of(
		CombatStyle.MELEE, ImmutableSet.of(Skill.ATTACK, Skill.STRENGTH),
		CombatStyle.RANGED, ImmutableSet.of(Skill.RANGED),
		CombatStyle.MAGIC, ImmutableSet.of(Skill.MAGIC));

	private final GameData data;

	public InventoryAdvisor(GameData data)
	{
		this.data = data;
	}

	/** Everything the list depends on, already computed by {@link AdviceService}. */
	@Value
	@Builder
	public static class Inputs
	{
		@NonNull
		RequirementContext context;
		@NonNull
		Monster monster;
		@NonNull
		ImmutableList<TaskItemStatus> taskItems;
		@NonNull
		@Builder.Default
		Optional<LocationOption> location = Optional.empty();
		/** The route shown with the location; empty when the player can use none. */
		@NonNull
		@Builder.Default
		Optional<RouteOption> route = Optional.empty();
		@NonNull
		@Builder.Default
		Optional<StyleLoadout> loadout = Optional.empty();
		@NonNull
		AdviceOptions options;
		boolean boss;
	}

	/** The list, plus whether cannon and burst supplies made it in. */
	@Value
	public static class Result
	{
		ImmutableList<InventoryItem> items;
		boolean cannonSuggested;
		boolean burstSuggested;
	}

	public Result advise(Inputs in)
	{
		List<InventoryItem> out = new ArrayList<>();
		taskItems(in, out);
		in.getLocation().ifPresent(o -> locationItems(o, in.getRoute(), in.getContext(), out));
		poisonCure(in, out);
		in.getLoadout().ifPresent(l -> loadoutSupplies(l, in.getContext(), out));
		boolean cannon = cannon(in, out);
		boolean burst = burst(in, out);
		extras(in, out);
		out.add(new InventoryItem(Category.GENERIC, FOOD, "Amount depends on your defence and the monster's max hit",
			ImmutableList.of(), Optional.empty(), Optional.empty(), Ownership.NOT_CHECKED, false));
		return new Result(ImmutableList.copyOf(out), cannon, burst);
	}

	// ---- task items

	private void taskItems(Inputs in, List<InventoryItem> out)
	{
		for (TaskItemStatus s : in.getTaskItems())
		{
			TaskItem item = s.getItem();
			if (!item.isMandatory())
			{
				continue;
			}
			switch (s.getStatus())
			{
				case CARRIED:
					out.add(item(Category.MANDATORY, item.getLabel(), reasonWithUnlock(item, in.getContext()),
						item.getCarriedItemIds(), in.getContext(), item.getQuantity(), true));
					break;
				case MISSING:
				{
					ImmutableList<Integer> ids = ImmutableList.<Integer>builder().addAll(item.getWornItemIds())
						.addAll(item.getCarriedItemIds()).build();
					out.add(new InventoryItem(Category.MANDATORY, item.getLabel(), item.getReason(), ids, Optional.empty(),
						item.getQuantity(), Ownership.MISSING, true));
					break;
				}
				default:
					// WORN is part of the recommended gear; EXEMPT needs nothing; SATISFIED weapons are the gear.
					break;
			}
		}
	}

	private static String reasonWithUnlock(TaskItem item, RequirementContext ctx)
	{
		if (item.getAutoUnlock().isPresent()
			&& RequirementEvaluator.evaluate(item.getAutoUnlock().get(), ctx).isMet())
		{
			return item.getReason() + " (used automatically: " + item.getAutoUnlock().get().getName() + ")";
		}
		return item.getReason();
	}

	// ---- location and route

	private void locationItems(LocationOption option, Optional<RouteOption> bestRoute, RequirementContext ctx,
		List<InventoryItem> out)
	{
		Location location = option.getLocation();
		for (Requirement r : location.getRequirements())
		{
			requirementItems(r, ctx, Category.MANDATORY, "Needed to reach " + location.getName(), Optional.empty(),
				true, out);
		}
		if (bestRoute.isPresent())
		{
			RouteOption route = bestRoute.get();
			TravelMethod method = route.getMethod();
			for (Requirement r : method.getRequirements())
			{
				requirementItems(r, ctx, Category.TELEPORT, "Travel to " + method.getDestination(),
					Optional.of(method.getName()), false, out);
			}
		}
	}

	/** Adds the items and runes a requirement asks for; for any-of, the first option that is not known unmet. */
	private void requirementItems(Requirement r, RequirementContext ctx, Category category, String reason,
		Optional<String> runesLabel, boolean mandatory, List<InventoryItem> out)
	{
		if (r.getType() == RequirementType.ITEM)
		{
			ItemRequirement i = (ItemRequirement) r;
			String label = i.getName().orElse(reason);
			Optional<String> qty = i.getQuantity() > 1 ? Optional.of(String.valueOf(i.getQuantity())) : Optional.empty();
			out.add(item(category, label, reason, i.getItemIds(), ctx, qty, mandatory, true));
		}
		else if (r.getType() == RequirementType.RUNES)
		{
			RunesRequirement runes = (RunesRequirement) r;
			boolean owned = RequirementEvaluator.evaluate(runes, ctx).isMet();
			ImmutableList<Integer> ids = runes.getRunes().stream().map(Spell.RuneCost::getItemId)
				.collect(ImmutableList.toImmutableList());
			out.add(new InventoryItem(category, runesLabel.map(n -> n + " runes").orElse("Runes"), reason, ids,
				owned ? Optional.of(ids.get(0)) : Optional.empty(), Optional.of(runeText(runes.getRunes())),
				owned ? Ownership.OWNED : Ownership.MISSING, mandatory));
		}
		else if (r.getType() == RequirementType.ANY_OF)
		{
			List<Requirement> met = new ArrayList<>();
			Requirement uncertain = null;
			for (Requirement option : ((AnyOfRequirement) r).getOf())
			{
				RequirementStatus status = RequirementEvaluator.evaluate(option, ctx).getStatus();
				if (status == RequirementStatus.MET)
				{
					met.add(option);
				}
				else if (status == RequirementStatus.UNKNOWN && uncertain == null)
				{
					uncertain = option;
				}
			}
			if (met.stream().anyMatch(o -> !carriesItems(o)))
			{
				// A diary, quest or level the player has already covers it: nothing to bring.
				return;
			}
			Requirement pick = met.isEmpty() ? uncertain : met.get(0);
			if (pick != null)
			{
				requirementItems(pick, ctx, category, reason, runesLabel, mandatory, out);
			}
		}
	}

	private static boolean carriesItems(Requirement r)
	{
		return r.getType() == RequirementType.ITEM || r.getType() == RequirementType.RUNES
			|| r.getType() == RequirementType.ANY_OF;
	}

	// ---- poison

	private void poisonCure(Inputs in, List<InventoryItem> out)
	{
		Poison poison = in.getMonster().getPoison();
		if (poison != Poison.POISON && poison != Poison.VENOM)
		{
			return;
		}
		Supply immunity = data.supply(Supply.POISON_IMMUNITY);
		boolean immune = in.getLoadout().map(l -> l.getLoadout().getItems().values().stream()
			.anyMatch(i -> immunity.getItemIds().contains(i.getId()))).orElse(false);
		if (immune)
		{
			return;
		}
		RequirementContext ctx = in.getContext();
		Supply antipoison = data.supply(Supply.ANTIPOISON);
		if (poison == Poison.POISON)
		{
			out.add(item(Category.POISON_CURE, antipoison.getLabel(), "The monster can poison you",
				antipoison.getItemIds(), ctx, Optional.empty(), false));
			return;
		}
		Supply antivenom = data.supply(Supply.ANTIVENOM);
		if (!ctx.getOwned().ownsAny(antivenom.getItemIds()) && ctx.getOwned().ownsAny(antipoison.getItemIds()))
		{
			out.add(item(Category.POISON_CURE, antipoison.getLabel(),
				"The monster can envenom you; an antipoison turns venom into poison, a second dose cures it",
				antipoison.getItemIds(), ctx, Optional.empty(), false));
			return;
		}
		out.add(item(Category.POISON_CURE, antivenom.getLabel(), "The monster can envenom you", antivenom.getItemIds(),
			ctx, Optional.empty(), false));
	}

	// ---- loadout ammunition and runes

	private void loadoutSupplies(StyleLoadout styleLoadout, RequirementContext ctx, List<InventoryItem> out)
	{
		Loadout loadout = styleLoadout.getLoadout();
		Optional<EquipmentItem> weapon = loadout.weapon();
		Optional<EquipmentItem> ammo = loadout.item(EquipmentSlot.AMMO);
		if (styleLoadout.getDps().getCombatStyle() == CombatStyle.RANGED && weapon.isPresent() && ammo.isPresent()
			&& data.ammoRule(weapon.get().getId()).map(r -> r.fires(ammo.get().getId())).orElse(false))
		{
			long have = ctx.getOwned().quantity(ammo.get().getId());
			out.add(new InventoryItem(Category.AMMO, ammo.get().getName(), "Ammunition for " + weapon.get().getName(),
				ImmutableList.of(ammo.get().getId()), Optional.of(ammo.get().getId()),
				Optional.of("you have " + have), Ownership.OWNED, false));
		}
		if (loadout.getSpell().isPresent())
		{
			Spell spell = loadout.getSpell().get();
			Set<Integer> provided = new HashSet<>();
			for (EquipmentItem worn : loadout.getItems().values())
			{
				provided.addAll(data.runeSupply().providedBy(worn.getId()));
			}
			List<Spell.RuneCost> needed = spell.getRunes().stream().filter(c -> !provided.contains(c.getItemId()))
				.collect(Collectors.toList());
			if (!needed.isEmpty())
			{
				RunesRequirement req = new RunesRequirement(ImmutableList.copyOf(needed));
				boolean owned = RequirementEvaluator.evaluate(req, ctx).isMet();
				ImmutableList<Integer> ids = needed.stream().map(Spell.RuneCost::getItemId)
					.collect(ImmutableList.toImmutableList());
				out.add(new InventoryItem(Category.RUNES, spell.getName() + " runes", "Runes for the recommended spell",
					ids, owned ? Optional.of(ids.get(0)) : Optional.empty(),
					Optional.of(runeText(needed) + " per cast"), owned ? Ownership.OWNED : Ownership.MISSING, false));
			}
		}
	}

	// ---- cannon and burst (never in ironman mode: the options say so)

	private List<Supply> cannonParts()
	{
		return ImmutableList.of(data.supply(Supply.CANNON_BASE), data.supply(Supply.CANNON_STAND),
			data.supply(Supply.CANNON_BARRELS), data.supply(Supply.CANNON_FURNACE), data.supply(Supply.CANNONBALLS));
	}

	/** Owns every cannon part and cannonballs, and may use a cannon (quest). The config option is not checked. */
	boolean canCannon(RequirementContext ctx)
	{
		for (Supply part : cannonParts())
		{
			if (!ctx.getOwned().ownsAny(part.getItemIds()))
			{
				return false;
			}
		}
		return RequirementEvaluator.all(data.supply(Supply.CANNON_QUEST).getRequirements(), ctx).isMet();
	}

	/** The best multi-target spell the player can cast now (spellbook, level, requirements, runes). */
	Optional<Spell> burstSpell(RequirementContext ctx)
	{
		if (!ctx.getProfile().getSpellbook().isPresent())
		{
			return Optional.empty();
		}
		return data.spells().stream()
			.filter(Spell::isMultiTarget)
			.filter(s -> s.getSpellbook() == ctx.getProfile().getSpellbook().get())
			.filter(s -> ctx.getProfile().level(Skill.MAGIC) >= s.getMagicLevel())
			.filter(s -> RequirementEvaluator.all(s.getRequirements(), ctx).isMet())
			.filter(s -> RequirementEvaluator.evaluate(new RunesRequirement(s.getRunes()), ctx).isMet())
			.max(Comparator.comparingInt(Spell::getMagicLevel).thenComparing(Spell::getName));
	}

	private boolean cannon(Inputs in, List<InventoryItem> out)
	{
		Optional<LocationOption> location = in.getLocation();
		if (!in.getOptions().isCannonAllowed() || !location.isPresent()
			|| location.get().getLocation().getCannon() != TriState.YES
			|| in.getMonster().getCannonImmune() == TriState.YES)
		{
			return false;
		}
		RequirementContext ctx = in.getContext();
		if (!canCannon(ctx))
		{
			return false;
		}
		for (Supply part : cannonParts())
		{
			out.add(item(Category.CANNON, part.getLabel(), part.getReason(), part.getItemIds(), ctx, Optional.empty(),
				false));
		}
		return true;
	}

	private boolean burst(Inputs in, List<InventoryItem> out)
	{
		Optional<LocationOption> location = in.getLocation();
		RequirementContext ctx = in.getContext();
		if (!in.getOptions().isBurstingAllowed() || !location.isPresent()
			|| location.get().getLocation().getGoodForBursting() != TriState.YES)
		{
			return false;
		}
		Optional<Spell> spell = burstSpell(ctx);
		if (!spell.isPresent())
		{
			return false;
		}
		Spell s = spell.get();
		ImmutableList<Integer> ids = s.getRunes().stream().map(Spell.RuneCost::getItemId)
			.collect(ImmutableList.toImmutableList());
		out.add(new InventoryItem(Category.BURST, s.getName() + " runes", "This location suits bursting or barraging",
			ids, Optional.of(ids.get(0)), Optional.of(runeText(s.getRunes()) + " per cast"), Ownership.OWNED, false));
		return true;
	}

	// ---- extras

	private void extras(Inputs in, List<InventoryItem> out)
	{
		RequirementContext ctx = in.getContext();
		for (TaskItemStatus s : in.getTaskItems())
		{
			TaskItem item = s.getItem();
			if (item.isMandatory())
			{
				continue;
			}
			ImmutableList<Integer> ids = ImmutableList.<Integer>builder().addAll(item.getWornItemIds())
				.addAll(item.getCarriedItemIds()).build();
			out.add(item(Category.EXTRA, item.getLabel(), item.getReason(), ids, ctx, item.getQuantity(), false));
		}
		in.getLoadout().ifPresent(l -> boosts(l, in.getOptions().getCombat(), ctx, out));
		Supply prayer = data.supply(Supply.PRAYER_RESTORE);
		if (in.isBoss() && ctx.getOwned().ownsAny(prayer.getItemIds()))
		{
			out.add(item(Category.EXTRA, prayer.getLabel(), prayer.getReason(), prayer.getItemIds(), ctx,
				Optional.empty(), false));
		}
	}

	/** The potions the config tells the DPS to assume, when they boost a skill of the recommended style. */
	private void boosts(StyleLoadout loadout, CombatAssumptions combat, RequirementContext ctx, List<InventoryItem> out)
	{
		Set<Skill> used = STYLE_SKILLS.get(loadout.getDps().getCombatStyle());
		for (Potion potion : Potion.values())
		{
			if (combat.getPotions().contains(potion) && !Collections.disjoint(potion.getSkills(), used))
			{
				Supply supply = data.supply(potion.getSupplyId());
				out.add(item(Category.EXTRA, supply.getLabel(), supply.getReason(), supply.getItemIds(), ctx,
					Optional.empty(), false));
			}
		}
	}

	// ---- helpers

	private static InventoryItem item(Category category, String label, String reason, List<Integer> ids,
		RequirementContext ctx, Optional<String> quantity, boolean mandatory)
	{
		return item(category, label, reason, ids, ctx, quantity, mandatory, false);
	}

	/** {@code exactIds}: the ids are game items as a requirement lists them, not stat-canonical ids. */
	private static InventoryItem item(Category category, String label, String reason, List<Integer> ids,
		RequirementContext ctx, Optional<String> quantity, boolean mandatory, boolean exactIds)
	{
		Optional<Integer> owned = ids.stream()
			.filter(id -> exactIds ? ctx.getOwned().heldQuantity(id) > 0 : ctx.getOwned().owns(id)).findFirst();
		List<Integer> ordered = new ArrayList<>();
		owned.ifPresent(ordered::add);
		for (int id : ids)
		{
			if (!owned.isPresent() || id != owned.get())
			{
				ordered.add(id);
			}
		}
		return new InventoryItem(category, label, reason, ImmutableList.copyOf(ordered), owned, quantity,
			owned.isPresent() ? Ownership.OWNED : Ownership.MISSING, mandatory);
	}

	static String runeText(List<Spell.RuneCost> runes)
	{
		return runes.stream().map(c -> c.getQuantity() + " " + c.getName()).collect(Collectors.joining(", "));
	}
}
