package com.slayercompanion.advice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.QuestRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.UnknownRequirement;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.location.LocationAdvice;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.task.SlayerTask;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import org.junit.Test;

/** Which spots the Shortest Path button may path to (pure; real data and fixtures). */
public class PathTargetsTest
{
	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);

	@Test
	public void sweepFollowsTheLocationRules()
	{
		int withTargets = 0;
		int checked = 0;
		for (Archetype a : Archetypes.all())
		{
			for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
			{
				for (boolean wilderness : new boolean[]{false, true})
				{
					AdviceOptions options = AdviceOptions.builder().allowWilderness(wilderness).build();
					for (SlayerTaskDef.MasterAssignment m : def.getMasters().isEmpty()
						? List.<SlayerTaskDef.MasterAssignment>of() : def.getMasters())
					{
						OptionalInt area = m.getMaster() == SlayerMaster.KONAR && !m.getKonarAreaIds().isEmpty()
							? OptionalInt.of(m.getKonarAreaIds().get(0)) : OptionalInt.empty();
						SlayerTask task = AdviceFixtures.assigned(def).toBuilder().master(Optional.of(m.getMaster()))
							.konarAreaId(area).build();
						TaskAdvice advice = service.build(task, a.getProfile(), a.getItems(), options);
						String what = a.getName() + " / " + def.getName() + " / " + m.getMaster() + " / wild "
							+ wilderness;
						check(what, advice, m.getMaster(), area, wilderness);
						withTargets += advice.getPathTargets().isEmpty() ? 0 : 1;
						checked++;
					}
				}
			}
		}
		assertTrue(withTargets + " of " + checked, withTargets > checked / 2);
	}

	private void check(String what, TaskAdvice advice, SlayerMaster master, OptionalInt area, boolean wilderness)
	{
		Map<String, Location> byId = data.locations().stream().collect(Collectors.toMap(Location::getId, l -> l));
		// One path goes to one location, so a point may repeat across locations (a shared entrance), not within one.
		Set<String> points = new HashSet<>();
		Map<String, Integer> perLocation = new HashMap<>();
		Set<String> allowed = PathTargets.offered(advice.getLocation().get()).stream().map(Location::getId)
			.collect(Collectors.toSet());
		for (PathTarget t : advice.getPathTargets())
		{
			Location loc = byId.get(t.getLocationId());
			assertTrue(what + ": " + t, allowed.contains(loc.getId()));
			assertTrue(what + ": duplicate " + t, points.add(t.getLocationId() + " " + t.getX() + "," + t.getY() + ","
				+ t.getPlane()));
			assertTrue(what, loc.getPoints().contains(new Location.MapPoint(t.getX(), t.getY(), t.getPlane())));
			perLocation.merge(loc.getId(), 1, Integer::sum);
			if (area.isPresent())
			{
				assertEquals(what + ": Konar area", area.getAsInt(), loc.getKonarAreaId().getAsInt());
			}
			if (master == SlayerMaster.KRYSTILIA)
			{
				assertTrue(what + ": Krystilia counts only Wilderness kills", loc.isWilderness());
			}
			else if (!wilderness)
			{
				assertFalse(what + ": Wilderness option off", loc.isWilderness());
			}
		}
		perLocation.values().forEach(n -> assertTrue(what, n <= PathTargets.PER_LOCATION));
	}

	@Test
	public void theChosenPlaceThenEveryOtherOfferedPlaceButNeverAnUnreachableOne()
	{
		List<Location> mapped = data.locations().stream().filter(l -> !l.getPoints().isEmpty()).limit(3)
			.collect(Collectors.toList());
		LocationOption a = option(mapped.get(0), LocationOption.Reach.REACHABLE);
		LocationOption b = option(mapped.get(1), LocationOption.Reach.UNCERTAIN);
		LocationOption c = option(mapped.get(2), LocationOption.Reach.UNREACHABLE);

		assertEquals("the panel lists b under Other places: it can be pathed to too",
			List.of(a.getLocation().getId(), b.getLocation().getId()), targeted(choice(List.of(a, b), List.of(c),
				Optional.of(a))));
		assertEquals("chosen first", List.of(b.getLocation().getId(), a.getLocation().getId()),
			targeted(choice(List.of(a, b), List.of(c), Optional.of(b))));
		assertEquals("no route the player can use, but they can walk", List.of(c.getLocation().getId()),
			targeted(choice(List.of(), List.of(c), Optional.of(c))));
		assertEquals(List.of(), targeted(choice(List.of(), List.of(c), Optional.empty())));
	}

	private static LocationOption option(Location l, LocationOption.Reach reach)
	{
		return new LocationOption(l, reach, Optional.empty(), ImmutableList.of(), ImmutableList.of());
	}

	private static LocationChoice choice(List<LocationOption> reachable, List<LocationOption> unreachable,
		Optional<LocationOption> chosen)
	{
		return new LocationChoice(new LocationAdvice(ImmutableList.copyOf(reachable), ImmutableList.copyOf(unreachable),
			ImmutableList.of()), chosen, Optional.empty(), ImmutableList.of(), false, false);
	}

	/** The locations targeted, in order. */
	private static List<String> targeted(LocationChoice choice)
	{
		return PathTargets.from(Optional.of(choice), List.of()).stream().map(PathTarget::getLocationId).distinct()
			.collect(Collectors.toList());
	}

	@Test
	public void uncertainLocationsWhenNothingIsCertainlyReachable()
	{
		// A chosen location that could not be fully checked is still pathed to (Warped Creatures was the
		// example until datagen found Shortest Path has no way into the Poison Waste Dungeon).
		Archetype maxed = Archetypes.maxedMain();
		int found = 0;
		for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
		{
			TaskAdvice advice = service.build(AdviceFixtures.assigned(def), maxed.getProfile(), maxed.getItems(),
				AdviceOptions.DEFAULTS);
			Optional<LocationOption> chosen = advice.getLocation().flatMap(LocationChoice::getChosen);
			if (chosen.isPresent() && chosen.get().getReach() == LocationOption.Reach.UNCERTAIN
				&& !chosen.get().getLocation().getPoints().isEmpty())
			{
				assertEquals(def.getName(), Optional.of(chosen.get().getLocation().getId()),
					advice.defaultPathLocation());
				found++;
			}
		}
		assertTrue("tasks whose chosen location is uncertain and mapped: " + found, found > 0);
	}

	@Test
	public void wildernessOptionAddsWildernessSpots()
	{
		Map<String, Location> byId = data.locations().stream().collect(Collectors.toMap(Location::getId, l -> l));
		Archetype maxed = Archetypes.maxedMain();
		int added = 0;
		for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
		{
			Set<String> on = locations(service.build(AdviceFixtures.assigned(def), maxed.getProfile(),
				maxed.getItems(), AdviceOptions.builder().allowWilderness(true).build()));
			added += on.stream().anyMatch(id -> byId.get(id).isWilderness()) ? 1 : 0;
		}
		assertTrue("tasks that gain Wilderness spots with the option on: " + added, added > 0);
	}

	@Test
	public void noMappedSpotMeansNoTargets()
	{
		// Zulrah's shrine has no pins on the wiki map and its route's last place is not mapped either.
		Archetype maxed = Archetypes.maxedMain();
		TaskAdvice advice = build("Zulrah", maxed, AdviceOptions.DEFAULTS);
		assertTrue(advice.getLocation().get().getChosen().isPresent());
		assertEquals(ImmutableList.of(), advice.getPathTargets());
	}

	@Test
	public void spreadKeepsACentralPinThenTheFarthest()
	{
		List<Location.MapPoint> pins = List.of(p(0, 0, 0), p(1, 0, 0), p(2, 0, 0), p(3, 0, 0), p(100, 0, 0),
			p(1, 0, 1));
		List<Location.MapPoint> kept = PathTargets.spread(pins, 3);
		assertEquals(List.of(p(2, 0, 0), p(1, 0, 1), p(100, 0, 0)), kept);
		assertEquals(List.of(p(5, 5, 0)), PathTargets.spread(List.of(p(5, 5, 0), p(5, 5, 0)), 5));
		assertEquals(List.of(), PathTargets.spread(List.of(), 5));
	}

	@Test
	public void itemRequirementsShortestPathCanCheck()
	{
		Requirement rope = new ItemRequirement(ImmutableList.of(954), 1);
		Requirement light = new AnyOfRequirement(ImmutableList.of(new ItemRequirement(ImmutableList.of(33, 32), 1),
			new UnknownRequirement("Fire of Eternal Light")));
		Requirement questOrItem = new AnyOfRequirement(ImmutableList.of(new ItemRequirement(ImmutableList.of(1), 1),
			new QuestRequirement("Dragon Slayer I", Optional.of(Quest.DRAGON_SLAYER_I), QuestState.FINISHED)));
		assertEquals(List.of(ImmutableMap.of(954, 1), ImmutableMap.of(33, 1, 32, 1)),
			PathTargets.locationItemGroups(List.of(rope, light, questOrItem)));
	}

	private Set<String> locations(TaskAdvice advice)
	{
		return advice.getPathTargets().stream().map(PathTarget::getLocationId).collect(Collectors.toSet());
	}

	private static Location.MapPoint p(int x, int y, int plane)
	{
		return new Location.MapPoint(x, y, plane);
	}

	private TaskAdvice build(String taskName, Archetype a, AdviceOptions options)
	{
		SlayerTaskDef def = AdviceFixtures.holdableTasks(data).stream().filter(d -> d.getName().equals(taskName))
			.findFirst().get();
		return service.build(AdviceFixtures.assigned(def), a.getProfile(), a.getItems(), options);
	}
}
