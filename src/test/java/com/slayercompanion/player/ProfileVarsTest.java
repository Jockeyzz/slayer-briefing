package com.slayercompanion.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import java.util.HashSet;
import java.util.OptionalInt;
import java.util.Set;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;

public class ProfileVarsTest
{
	@Test
	public void unlockBitsSpreadOverThreeVarps()
	{
		assertEquals(OptionalInt.of(VarPlayerID.SLAYER_REWARDS_UNLOCKS), ProfileVars.unlockVarp(0));
		assertEquals(OptionalInt.of(VarPlayerID.SLAYER_REWARDS_UNLOCKS), ProfileVars.unlockVarp(31));
		assertEquals(OptionalInt.of(VarPlayerID.SLAYER_REWARDS_UNLOCKS1), ProfileVars.unlockVarp(32));
		assertEquals(OptionalInt.of(VarPlayerID.SLAYER_REWARDS_UNLOCKS1), ProfileVars.unlockVarp(63));
		assertEquals(OptionalInt.of(VarPlayerID.SLAYER_REWARDS_UNLOCKS2), ProfileVars.unlockVarp(64));
		assertEquals(OptionalInt.empty(), ProfileVars.unlockVarp(96));
		assertEquals(OptionalInt.empty(), ProfileVars.unlockVarp(-1));

		assertTrue(ProfileVars.isUnlockBitSet(1 << 2, 34));
		assertFalse(ProfileVars.isUnlockBitSet(1 << 2, 33));
		assertTrue("bit 31 is the sign bit", ProfileVars.isUnlockBitSet(Integer.MIN_VALUE, 31));
	}

	@Test
	public void everyDiaryTierHasADistinctVarbit()
	{
		assertEquals(DiaryRegion.values().length * DiaryTier.values().length, ProfileVars.DIARIES.size());
		Set<Integer> varbits = new HashSet<>();
		ProfileVars.DIARIES.values().forEach(v -> assertTrue(varbits.add(v.getVarbit())));
	}
}
