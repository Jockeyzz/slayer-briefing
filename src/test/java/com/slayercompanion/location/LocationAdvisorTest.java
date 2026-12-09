package com.slayercompanion.location;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.location.LocationOption.Reach;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.requirement.RequirementContext;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class LocationAdvisorTest
{
	private static final int ABYSSAL_DEMONS = 42;
	private static final int BLOODVELD = 48;
	private static final int KALPHITES = 53;
	private static final int SMOKE_DEVILS = 95;
	private static final int DWARVES = 57;
	/** Konar areas (cache SlayerArea): 1 Catacombs of Kourend, 9 Slayer Tower. */
	private static final int AREA_CATACOMBS = 1;
	private static final int AREA_SLAYER_TOWER = 9;

	private final GameData data = TestGameData.get();
	private final LocationAdvisor advisor = new LocationAdvisor(data);

	private LocationAdvice advise(int taskId, Archetype who, OwnedItems owned, LocationOptions options,
		OptionalInt konarArea, Optional<SlayerMaster> master, Assumption... assumptions)
	{
		RequirementContext ctx = new RequirementContext(who.getProfile(), owned, ImmutableSet.copyOf(assumptions),
			data.runeSupply());
		return advisor.advise(new LocationRequest(TaskKey.of(taskId), konarArea, master, ctx, options));
	}

	private LocationAdvice advise(int taskId, Archetype who, OwnedItems owned, Assumption... assumptions)
	{
		return advise(taskId, who, owned, LocationOptions.DEFAULT, OptionalInt.empty(), Optional.empty(),
			assumptions);
	}

	/** The archetype's items plus extra bank items, so shared fixtures stay unchanged. */
	private static OwnedItems with(Archetype who, int... extraIds)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		for (ItemStorage storage : ItemStorage.values())
		{
			for (Map.Entry<Integer, Integer> e : who.getItems().contents(storage).entrySet())
			{
				b.add(storage, e.getKey(), e.getValue());
			}
			b.seen(storage);
		}
		for (int id : extraIds)
		{
			b.add(ItemStorage.BANK, id, 1);
		}
		return b.build();
	}

	private static String bestId(LocationAdvice advice)
	{
		return advice.best().map(o -> o.getLocation().getId()).orElse("none");
	}

	@Test
	public void archetypesWithDifferentTeleportsGetDifferentAnswers()
	{
		// mid-main with a slayer ring: Priest in Peril is done, so the ring reaches the Slayer Tower; no Xeric's
		// talisman, and the Kourend Castle Teleport needs Client of Kourend.
		Archetype mid = Archetypes.midMain();
		LocationAdvice midAdvice = advise(ABYSSAL_DEMONS, mid, with(mid, ItemID.SLAYER_RING_8));
		assertTrue(bestId(midAdvice), bestId(midAdvice).startsWith("abyssal-demons/slayer-tower"));
		assertEquals("slayer-ring-slayer-tower", midAdvice.best().get().getBestRoute().get().getMethod().getId());

		// maxed-main with only Xeric's talisman: the Slayer Tower routes need a ring, fairy rings or the Arceuus
		// spellbook (maxed-main is on Ancients), so the Catacombs are the only reachable place.
		Archetype maxed = Archetypes.maxedMain();
		LocationAdvice maxedAdvice = advise(ABYSSAL_DEMONS, maxed, with(maxed, ItemID.XERIC_TALISMAN));
		assertEquals("abyssal-demons/catacombs-of-kourend", bestId(maxedAdvice));
		assertEquals("xerics-talisman-heart", maxedAdvice.best().get().getBestRoute().get().getMethod().getId());
		assertTrue(maxedAdvice.getUnreachable().stream().anyMatch(o -> o.getLocation().getId()
			.equals("abyssal-demons/slayer-tower-basement")));
	}

	@Test
	public void fasterRouteWinsWhenBothAreUsable()
	{
		Archetype maxed = Archetypes.maxedMain();
		LocationAdvice advice = advise(ABYSSAL_DEMONS, maxed,
			with(maxed, ItemID.XERIC_TALISMAN, ItemID.SLAYER_RING_8));
		assertEquals(Reach.REACHABLE, advice.getReachable().get(1).getReach());
		double first = advice.getReachable().get(0).getBestRoute().get().totalSeconds();
		double second = advice.getReachable().get(1).getBestRoute().get().totalSeconds();
		assertTrue(first <= second);
		for (LocationOption option : advice.getReachable())
		{
			RouteOption best = option.getBestRoute().get();
			assertTrue(best.getAccess().isMet());
			assertTrue("routes sorted", option.getRoutes().get(0).totalSeconds() <= best.totalSeconds()
				|| !option.getRoutes().get(0).getAccess().isMet());
		}
	}

	@Test
	public void walkRoutesMakeTownLocationsReachableButRankAfterTeleports()
	{
		// A place next to a town is reachable on foot ("Walk from Falador"), instead of
		// "No listed teleport you can use". Dwarves at Ice Mountain / the Dwarven Mine: a fresh account owns nothing.
		Archetype fresh = Archetypes.freshIronman();
		LocationAdvice dwarves = advise(DWARVES, fresh, fresh.getItems());
		LocationOption best = dwarves.best().get();
		assertEquals(Reach.REACHABLE, best.getReach());
		assertTrue(best.getBestRoute().get().isWalk());
		assertTrue(best.getBestRoute().get().getMethod().getName().startsWith("Walk from "));

		// Everywhere: a location reached by a teleport comes before every location only walked to.
		Archetype maxed = Archetypes.maxedMain();
		for (SlayerTaskDef t : LocationCoverageTest.holdableTasks(data))
		{
			LocationAdvice advice = advisor.advise(new LocationRequest(t.getKey(), OptionalInt.empty(),
				Optional.empty(), new RequirementContext(maxed.getProfile(), maxed.getItems(), ImmutableSet.of(),
				data.runeSupply()), LocationOptions.DEFAULT));
			boolean walkSeen = false;
			for (LocationOption o : advice.getReachable())
			{
				if (o.getReach() != Reach.REACHABLE)
				{
					break;
				}
				boolean walk = o.getBestRoute().get().isWalk();
				assertFalse(t.getName() + ": teleport location after a walk-only one", walkSeen && !walk);
				walkSeen |= walk;
			}
		}
	}

	@Test
	public void konarPinsTheArea()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems owned = with(maxed, ItemID.XERIC_TALISMAN, ItemID.SLAYER_RING_8);
		LocationAdvice tower = advise(ABYSSAL_DEMONS, maxed, owned, LocationOptions.DEFAULT,
			OptionalInt.of(AREA_SLAYER_TOWER), Optional.of(SlayerMaster.KONAR));
		assertFalse(tower.getReachable().isEmpty());
		for (LocationOption o : tower.getReachable())
		{
			assertEquals(AREA_SLAYER_TOWER, o.getLocation().getKonarAreaId().getAsInt());
		}
		LocationAdvice catacombs = advise(ABYSSAL_DEMONS, maxed, owned, LocationOptions.DEFAULT,
			OptionalInt.of(AREA_CATACOMBS), Optional.of(SlayerMaster.KONAR));
		assertEquals("abyssal-demons/catacombs-of-kourend", bestId(catacombs));
		assertEquals(1, catacombs.getReachable().size());

		// An area without a curated location for this task (Giants' Den, 48; every real assignment is covered):
		// nothing is suggested, and the note says why.
		LocationAdvice abyss = advise(ABYSSAL_DEMONS, maxed, owned, LocationOptions.DEFAULT, OptionalInt.of(48),
			Optional.of(SlayerMaster.KONAR));
		assertTrue(abyss.getReachable().isEmpty());
		assertTrue(abyss.getNotes().toString(), abyss.getNotes().get(0).contains("Konar's assigned area"));
	}

	@Test
	public void wildernessOnlyWhenAllowedOrRequired()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems owned = with(maxed, ItemID.XERIC_TALISMAN);
		String wsc = "abyssal-demons/wilderness-slayer-cave";

		LocationAdvice normal = advise(ABYSSAL_DEMONS, maxed, owned);
		LocationOption excluded = find(normal, wsc);
		assertEquals(Reach.UNREACHABLE, excluded.getReach());
		assertEquals(LocationAdvisor.WILDERNESS_OFF, excluded.getMissing().get(0));

		LocationAdvice allowed = advise(ABYSSAL_DEMONS, maxed, owned, LocationOptions.DEFAULT.withAllowWilderness(true),
			OptionalInt.empty(), Optional.of(SlayerMaster.DURADEL));
		// Allowed, but its only route (ring of dueling to the Ferox Enclave) needs a ring the archetype lacks.
		LocationOption noRing = find(allowed, wsc);
		assertEquals(Reach.UNREACHABLE, noRing.getReach());
		String missing = String.join(" | ", noRing.getMissing());
		assertTrue(missing, missing.contains("Ring of dueling"));
		assertEquals("abyssal-demons/catacombs-of-kourend", bestId(allowed));

		OwnedItems withRing = with(maxed, ItemID.XERIC_TALISMAN, ItemID.RING_OF_DUELING_8);
		LocationAdvice allowedWithRing = advise(ABYSSAL_DEMONS, maxed, withRing,
			LocationOptions.DEFAULT.withAllowWilderness(true), OptionalInt.empty(), Optional.of(SlayerMaster.DURADEL));
		assertEquals(Reach.REACHABLE, find(allowedWithRing, wsc).getReach());

		LocationAdvice krystilia = advise(ABYSSAL_DEMONS, maxed, withRing, LocationOptions.DEFAULT,
			OptionalInt.empty(), Optional.of(SlayerMaster.KRYSTILIA));
		assertEquals(1, krystilia.getReachable().size());
		assertEquals(wsc, krystilia.getReachable().get(0).getLocation().getId());
		assertEquals(LocationAdvisor.KRYSTILIA_ONLY_WILDERNESS,
			find(krystilia, "abyssal-demons/catacombs-of-kourend").getMissing().get(0));
	}

	@Test
	public void allUnreachableSaysWhatIsMissing()
	{
		// Fresh ironman without a house fairy ring: the Smoke Devil Dungeon's only route is fairy ring BKP.
		Archetype fresh = Archetypes.freshIronman();
		LocationAdvice advice = advise(SMOKE_DEVILS, fresh, fresh.getItems());
		assertFalse(advice.best().isPresent());
		assertTrue(advice.getReachable().isEmpty());
		LocationOption sdd = advice.getUnreachable().get(0);
		String missing = String.join(" | ", sdd.getMissing());
		assertTrue(missing, missing.contains("Fairy ring BKP: "));
		assertTrue(missing, missing.contains("Not enabled in config: House fairy ring"));
		assertTrue(missing, missing.contains("Fairytale I - Growing Pains"));
		assertTrue(missing, missing.contains("One of: Needs Dramen staff or lunar staff"));

		// With the assumption, a dramen staff and the quest, the same dungeon becomes reachable.
		PlayerProfile questDone = fresh.getProfile().toBuilder()
			.quest(net.runelite.api.Quest.FAIRYTALE_I__GROWING_PAINS, net.runelite.api.QuestState.FINISHED).build();
		Archetype withQuest = new Archetype(fresh.getName(), fresh.getDescription(), questDone, fresh.getItems());
		LocationAdvice reachable = advise(SMOKE_DEVILS, withQuest, with(fresh, ItemID.DRAMEN_STAFF),
			Assumption.HOUSE_FAIRY_RING);
		assertEquals("smoke-devils/smoke-devil-dungeon", bestId(reachable));
		assertFalse(reachable.best().get().getBestRoute().get().isEstimateComplete());
	}

	@Test
	public void taskWithoutLocationsIsExplained()
	{
		// Every task a player can hold has locations (LocationCoverageTest); the generic boss task has none because
		// the game reports the chosen boss instead.
		LocationAdvice advice = advise(TaskKey.BOSS_TASK_ID, Archetypes.midMain(), Archetypes.midMain().getItems());
		assertTrue(advice.getReachable().isEmpty() && advice.getUnreachable().isEmpty());
		assertEquals("No location data for this task", advice.getNotes().get(0));
	}

	@Test
	public void locationRequirementsBlockAccess()
	{
		// Kalphite Lair: one rope each visit unless the Hard Desert Diary is done (wiki Kalphite Lair). The player
		// can use fairy ring BIQ, so only the rope decides.
		Archetype fresh = Archetypes.freshIronman();
		PlayerProfile questDone = fresh.getProfile().toBuilder()
			.quest(net.runelite.api.Quest.FAIRYTALE_I__GROWING_PAINS, net.runelite.api.QuestState.FINISHED).build();
		Archetype player = new Archetype(fresh.getName(), fresh.getDescription(), questDone, fresh.getItems());
		LocationAdvice noRope = advise(KALPHITES, player, with(fresh, ItemID.DRAMEN_STAFF), Assumption.HOUSE_FAIRY_RING);
		LocationOption lair = find(noRope, "kalphites/kalphite-lair");
		assertEquals(Reach.UNREACHABLE, lair.getReach());
		assertEquals("One of: Needs Rope; Needs the Desert Hard diary", lair.getMissing().get(0));
		assertEquals(Reach.REACHABLE, find(noRope, "kalphites/kalphite-cave").getReach());

		LocationAdvice withRope = advise(KALPHITES, player, with(fresh, ItemID.DRAMEN_STAFF, ItemID.ROPE),
			Assumption.HOUSE_FAIRY_RING);
		assertEquals(Reach.REACHABLE, find(withRope, "kalphites/kalphite-lair").getReach());
		// the lair entrance is mapped now (Kalphite Queen/Strategies), 24 tiles from BIQ against the cave's
		// 69, so with a rope the lair ranks first; the cave stays listed with its own path button.
		assertEquals("kalphites/kalphite-lair", bestId(withRope));
		assertTrue(find(withRope, "kalphites/kalphite-lair").getBestRoute().get().isTimed());
	}

	@Test
	public void cannonAndBurstingOnlyRankWhenEnabled()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems owned = with(maxed, ItemID.XERIC_TALISMAN, ItemID.SLAYER_RING_8);
		// Bloodveld: the Catacombs are not cannonable, the Stronghold Slayer Cave is (wiki task page table).
		LocationAdvice plain = advise(BLOODVELD, maxed, owned);
		LocationAdvice cannon = advise(BLOODVELD, maxed, owned, LocationOptions.DEFAULT.withCannon(true),
			OptionalInt.empty(), Optional.empty());
		assertEquals("bloodveld/stronghold-slayer-cave", bestId(cannon));
		assertEquals(com.slayercompanion.data.TriState.YES, cannon.best().get().getLocation().getCannon());
		assertEquals("same locations, other order", sorted(ids(plain)), sorted(ids(cannon)));

		// Abyssal demons: only the Catacombs are good for bursting in the data.
		LocationAdvice burst = advise(ABYSSAL_DEMONS, maxed, owned, LocationOptions.DEFAULT.withBursting(true),
			OptionalInt.empty(), Optional.empty());
		assertEquals("abyssal-demons/catacombs-of-kourend", bestId(burst));
	}

	private static java.util.List<String> ids(LocationAdvice advice)
	{
		return advice.getReachable().stream().map(o -> o.getLocation().getId()).collect(Collectors.toList());
	}

	private static java.util.List<String> sorted(java.util.List<String> ids)
	{
		return ids.stream().sorted().collect(Collectors.toList());
	}

	private static LocationOption find(LocationAdvice advice, String id)
	{
		return java.util.stream.Stream.concat(advice.getReachable().stream(), advice.getUnreachable().stream())
			.filter(o -> o.getLocation().getId().equals(id)).findFirst()
			.orElseThrow(() -> new AssertionError("no option " + id));
	}
}
