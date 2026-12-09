package com.slayercompanion.advice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.TravelMethod;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.gear.ExcludedItem;
import com.slayercompanion.gear.GearOptimizer;
import com.slayercompanion.gear.GearRequest;
import com.slayercompanion.gear.GearResult;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.Diary;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.requirement.RequirementContext;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.task.SlayerTask;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.Test;

/** Regression tests for defects found in code review. */
public class ReviewFindingsTest
{
	private static final int ROPE = 954;
	private static final int GLORY_UNCHARGED = 1704;
	private static final int GLORY_4 = 1712;
	private static final int TOXIC_BLOWPIPE = 12926;
	private static final int BLAZING_BLOWPIPE = 28688;

	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);

	/** The tracker files a charged glory under its stat record (the uncharged one); the teleport must still count. */
	@Test
	public void aChargedGloryCountsForItsTeleportAfterStatCanonicalisation()
	{
		TravelMethod glory = data.travelMethod("amulet-of-glory-al-kharid").get();
		Archetype mid = Archetypes.midMain();
		OwnedItems charged = OwnedItems.builder().add(ItemStorage.WORN, GLORY_UNCHARGED, GLORY_4, 1).build();
		OwnedItems uncharged = OwnedItems.builder().add(ItemStorage.WORN, GLORY_UNCHARGED, 1).build();
		assertTrue(RequirementEvaluator.all(glory.getRequirements(),
			RequirementContext.of(mid.getProfile(), charged)).isMet());
		assertFalse(RequirementEvaluator.all(glory.getRequirements(),
			RequirementContext.of(mid.getProfile(), uncharged)).isMet());
	}

	/** Kalphite Lair: rope or the hard Desert diary. With the diary, an owned rope is not "needed". */
	@Test
	public void anAnyOfMetByADiaryListsNoItem()
	{
		Archetype maxed = Archetypes.maxedMain();
		Archetype mid = Archetypes.midMain();
		assertTrue(maxed.getProfile().hasDiary(new Diary(
			DiaryRegion.DESERT, DiaryTier.HARD)));
		assertFalse(mid.getProfile().hasDiary(new Diary(
			DiaryRegion.DESERT, DiaryTier.HARD)));
		assertFalse(listsRope(lair(maxed.getProfile(), withRope(maxed.getItems()))));
		assertTrue(listsRope(lair(mid.getProfile(), withRope(mid.getItems()))));
	}

	/** Cannon spots rank first only for a player who could fire a cannon there (cannon is on by default). */
	@Test
	public void cannonRankingNeedsACannon()
	{
		Archetype mid = Archetypes.midMain();
		AdviceOptions on = AdviceOptions.builder().cannon(true).build();
		AdviceOptions off = AdviceOptions.builder().cannon(false).build();
		for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
		{
			SlayerTask task = AdviceFixtures.assigned(def);
			assertEquals(def.getName(), chosen(service.build(task, mid.getProfile(), mid.getItems(), off)),
				chosen(service.build(task, mid.getProfile(), mid.getItems(), on)));
		}
	}

	/** Two blowpipes sharing one stat record were counted like 2 darts and both hidden ("fewer than 100"). */
	@Test
	public void twoKindsOfBlowpipeAreNotCountedLikeAmmo()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems owned = OwnedItems.builder()
			.add(ItemStorage.BANK, TOXIC_BLOWPIPE, TOXIC_BLOWPIPE, 1)
			.add(ItemStorage.BANK, TOXIC_BLOWPIPE, BLAZING_BLOWPIPE, 1)
			.build();
		GearResult result = new GearOptimizer(data).optimise(GearRequest.builder().owned(owned)
			.profile(maxed.getProfile()).monster(data.monster("abyssal-demon#standard").get()).build());
		assertTrue(result.getExcluded().stream().noneMatch(e -> e.getItemId() == TOXIC_BLOWPIPE
			&& e.getReason() == ExcludedItem.Reason.TOO_FEW));
	}

	private TaskAdvice lair(PlayerProfile profile, OwnedItems owned)
	{
		SlayerTaskDef kalphites = data.tasks().stream().filter(t -> t.getName().equals("Kalphites")).findFirst().get();
		SlayerTask task = AdviceFixtures.assigned(kalphites).toBuilder().master(Optional.of(SlayerMaster.KONAR))
			.konarAreaId(OptionalInt.of(11)).build();
		TaskAdvice advice = service.build(task, profile, owned, AdviceOptions.builder().build());
		assertEquals("kalphites/kalphite-lair", chosen(advice));
		return advice;
	}

	private static boolean listsRope(TaskAdvice advice)
	{
		return advice.getInventory().stream().anyMatch(i -> i.getItemIds().contains(ROPE));
	}

	private static OwnedItems withRope(OwnedItems items)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		for (ItemStorage storage : ItemStorage.values())
		{
			if (items.isSeen(storage))
			{
				b.seen(storage);
				items.contents(storage).forEach((id, qty) -> b.add(storage, id, qty));
			}
		}
		items.getBankCapturedAt().ifPresent(b::bankCapturedAt);
		return b.add(ItemStorage.INVENTORY, ROPE, 1).build();
	}

	private static String chosen(TaskAdvice advice)
	{
		return advice.getLocation().flatMap(LocationChoice::getChosen).map(o -> o.getLocation().getId()).orElse("none");
	}
}
