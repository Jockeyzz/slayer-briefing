package com.slayercompanion.location;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.TravelMethod;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.RunesRequirement;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.requirement.RequirementContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Location coverage over every task a player can hold, and the start of the layer-5 sweep (TESTING.md): every
 * archetype against every task. The sweep writes {@code build/reports/locations/sweep.txt}, reviewed by hand.
 */
public class LocationCoverageTest
{
	/** Enough of any rune for every cast a test needs. */
	private static final int PLENTY = 10_000;

	private final GameData data = TestGameData.get();
	private final LocationAdvisor advisor = new LocationAdvisor(data);

	/**
	 * Tasks a player can hold: assigned by a master, or a boss sub-task (picked through the generic boss task).
	 * The generic boss task itself has no monsters: the game reports the chosen boss instead.
	 */
	static List<SlayerTaskDef> holdableTasks(GameData data)
	{
		return data.tasks().stream()
			.filter(t -> !t.getMonsterKeys().isEmpty() && (!t.getMasters().isEmpty() || t.isBoss()))
			.collect(Collectors.toList());
	}

	@Test
	public void everyHoldableTaskHasALocation()
	{
		List<String> missing = new ArrayList<>();
		for (SlayerTaskDef t : holdableTasks(data))
		{
			if (data.locations(t.getKey()).isEmpty())
			{
				missing.add(t.getKey() + " " + t.getName());
			}
		}
		assertTrue("tasks without locations: " + missing, missing.isEmpty());
	}

	/**
	 * Every master's assignment has a location that master's rules allow, which maxed-main (holding every route item,
	 * on some spellbook) can reach: Krystilia only counts Wilderness kills, and Konar pins each of her areas. This
	 * found 18 Krystilia tasks with no Wilderness location at all, which the task-level checks above missed.
	 */
	@Test
	public void everyMasterAssignmentHasALocationItsRulesAllow()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems owned = withEveryRouteItem(maxed.getItems());
		List<String> problems = new ArrayList<>();
		for (SlayerTaskDef t : holdableTasks(data))
		{
			for (SlayerTaskDef.MasterAssignment assignment : t.getMasters())
			{
				SlayerMaster master = assignment.getMaster();
				List<OptionalInt> areas = master == SlayerMaster.KONAR
					? assignment.getKonarAreaIds().stream().map(OptionalInt::of).collect(Collectors.toList())
					: ImmutableList.of(OptionalInt.empty());
				for (OptionalInt area : areas)
				{
					if (!reachableFor(t, master, area, maxed, owned))
					{
						problems.add(t.getKey() + " " + t.getName() + " (" + master
							+ area.stream().mapToObj(a -> " area " + a).findFirst().orElse("") + ")");
					}
				}
			}
		}
		assertTrue("assignments without a location the master's rules allow:\n  " + String.join("\n  ", problems),
			problems.isEmpty());
	}

	private boolean reachableFor(SlayerTaskDef t, SlayerMaster master, OptionalInt area, Archetype who,
		OwnedItems owned)
	{
		for (Spellbook book : Spellbook.values())
		{
			PlayerProfile profile = who.getProfile().toBuilder().spellbook(Optional.of(book)).build();
			LocationAdvice advice = advisor.advise(new LocationRequest(t.getKey(), area, Optional.of(master),
				new RequirementContext(profile, owned, ImmutableSet.copyOf(Assumption.values()), data.runeSupply()),
				new LocationOptions(true, false, false)));
			if (!advice.getReachable().isEmpty())
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Tasks whose every location or route depends on a fact the plugin cannot read, so even maxed-main only gets
	 * "uncertain" (key: {@code TaskKey#toString}). Each reason is an {@code unknown} requirement in the curated data.
	 */
	private static final ImmutableMap<String, String> ONLY_UNCERTAIN = ImmutableMap.<String, String>builder()
		.put("task 61", "Wall beasts: Lumbridge Swamp Caves need a rope the first time only")
		.put("task 98/1", "Kree'arra: any crossbow for the mith grapple (not itemised)")
		.put("task 98/15", "Scorpia: the wiki names only levers and obelisks, not modelled as travel")
		.put("task 98/17", "Barrows: the teleports need Drezel's warning / a past barrier crossing")
		.put("task 98/21", "Abyssal Sire: the Abyss must have been visited once")
		.put("task 98/32", "Shellbane gryphon: fairy ring CJQ needs a Great Conch visit")
		.put("task 98/33", "Maggot King: Drakan's medallion Castle Drakan option needs the shrine")
		.put("task 106", "Fossil Island wyverns: digsite pendant option unlocked at the Strange Machine")
		.put("task 122", "Warped creatures: spirit tree needs partial Path of Glouphrie")
		.put("task 126", "Custodian stalkers: fairy ring AIS needs a Regulus trip, Ates statue needs activating")
		.put("task 128", "Gryphons: fairy ring CJQ needs a Great Conch visit")
		.put("task 129", "Aquanites: the Ynysdail rowboat must have been built")
		.put("task 130", "Frost dragons: fairy ring DLP needs a Grimstone mooring")
		.put("task 131", "Venators: Drakan's medallion Castle Drakan option needs the shrine")
		.build();

	/**
	 * Every task has a location maxed-main can reach with nothing known to be missing, on some spellbook, once it
	 * holds the items the routes name (items are obtainable; levels, quests, diaries and unlocks are checked). The
	 * location is fully REACHABLE except for {@link #ONLY_UNCERTAIN}, which must stay exactly that set.
	 */
	@Test
	public void maxedMainCanReachEveryTask()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems owned = withEveryRouteItem(maxed.getItems());
		LocationOptions anywhere = new LocationOptions(true, false, false);
		List<String> problems = new ArrayList<>();
		Set<String> onlyUncertain = new TreeSet<>();
		for (SlayerTaskDef t : holdableTasks(data))
		{
			boolean reached = false;
			boolean anyReachable = false;
			Set<String> missing = new TreeSet<>();
			for (Spellbook book : Spellbook.values())
			{
				PlayerProfile profile = maxed.getProfile().toBuilder().spellbook(Optional.of(book)).build();
				LocationAdvice advice = advisor.advise(request(t, profile, owned,
					ImmutableSet.copyOf(Assumption.values()), anywhere));
				reached |= advice.getReachable().stream().anyMatch(o -> o.getReach() == LocationOption.Reach.REACHABLE);
				anyReachable |= !advice.getReachable().isEmpty();
				advice.getReachable().forEach(o -> missing.add(o.getLocation().getId() + " uncertain"));
				advice.getUnreachable().forEach(o -> missing.add(o.getLocation().getId() + " " + o.getMissing()));
			}
			if (!anyReachable)
			{
				problems.add(t.getKey() + " " + t.getName() + ": " + missing);
			}
			else if (!reached)
			{
				onlyUncertain.add(t.getKey().toString());
			}
		}
		assertTrue("maxed-main cannot reach:\n  " + String.join("\n  ", problems), problems.isEmpty());
		assertEquals(new TreeSet<>(ONLY_UNCERTAIN.keySet()), onlyUncertain);
	}

	/**
	 * Every archetype against every task: once as the fixtures stand (they own no teleport items, so this mostly
	 * counts), and once holding every item the routes name, so what stays unreachable is locked by levels,
	 * quests, diaries or unlocks.
	 */
	@Test
	public void sweepArchetypesOverTasks() throws IOException
	{
		List<String> out = new ArrayList<>();
		for (Archetype who : Archetypes.all())
		{
			sweep(out, who.getName() + " (own items)", who.getProfile(), who.getItems(), false);
			sweep(out, who.getName() + " (+ route items)", who.getProfile(), withEveryRouteItem(who.getItems()), true);
		}
		Path path = Paths.get("build", "reports", "locations", "sweep.txt");
		Files.createDirectories(path.getParent());
		Files.write(path, out, StandardCharsets.UTF_8);
	}

	private void sweep(List<String> out, String label, PlayerProfile profile, OwnedItems owned, boolean details)
	{
		List<SlayerTaskDef> tasks = holdableTasks(data);
		List<String> unreachable = new ArrayList<>();
		int uncertainOnly = 0;
		for (SlayerTaskDef t : tasks)
		{
			LocationAdvice advice = advisor.advise(request(t, profile, owned, ImmutableSet.of(),
				LocationOptions.DEFAULT));
			if (advice.getReachable().isEmpty())
			{
				String why = advice.getUnreachable().stream().findFirst()
					.map(o -> o.getLocation().getId() + " " + o.getMissing()).orElse("no location");
				unreachable.add(t.getKey() + " " + t.getName() + " — " + why);
			}
			else if (advice.getReachable().stream().noneMatch(o -> o.getReach() == LocationOption.Reach.REACHABLE))
			{
				uncertainOnly++;
			}
		}
		out.add(String.format("== %s: %d tasks, %d unreachable, %d only uncertain", label, tasks.size(),
			unreachable.size(), uncertainOnly));
		if (details)
		{
			unreachable.forEach(u -> out.add("  " + u));
		}
	}

	private LocationRequest request(SlayerTaskDef t, PlayerProfile profile, OwnedItems owned,
		ImmutableSet<Assumption> assumptions, LocationOptions options)
	{
		return new LocationRequest(t.getKey(), OptionalInt.empty(), Optional.empty(),
			new RequirementContext(profile, owned, assumptions, data.runeSupply()), options);
	}

	/** The archetype's items plus every item and rune any location or travel method names. */
	private OwnedItems withEveryRouteItem(OwnedItems base)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		for (ItemStorage storage : ItemStorage.values())
		{
			for (Map.Entry<Integer, Integer> e : base.contents(storage).entrySet())
			{
				b.add(storage, e.getKey(), e.getValue());
			}
			b.seen(storage);
		}
		List<Requirement> all = new ArrayList<>();
		data.travelMethods().stream().map(TravelMethod::getRequirements).forEach(all::addAll);
		data.locations().stream().map(Location::getRequirements).forEach(all::addAll);
		addItems(b, all);
		return b.build();
	}

	private static void addItems(OwnedItems.Builder b, Collection<Requirement> requirements)
	{
		for (Requirement r : requirements)
		{
			if (r instanceof ItemRequirement)
			{
				ItemRequirement item = (ItemRequirement) r;
				item.getItemIds().forEach(id -> b.add(ItemStorage.BANK, id, Math.max(1, item.getQuantity())));
			}
			else if (r instanceof RunesRequirement)
			{
				((RunesRequirement) r).getRunes().forEach(c -> b.add(ItemStorage.BANK, c.getItemId(), PLENTY));
			}
			else if (r instanceof AnyOfRequirement)
			{
				addItems(b, ((AnyOfRequirement) r).getOf());
			}
		}
	}
}
