package com.slayercompanion.combat;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * Hand-computed examples from the wiki formula pages (worked in docs/research/oracle.md, "Proven result").
 */
public class HitFormulasTest
{
	@Test
	public void hitChanceWhenAttackRollIsHigher()
	{
		// 99 Attack, whip Lash vs abyssal demon: 1 - (12096 + 2) / (2 * (15768 + 1)).
		assertEquals(0.6163992643794787, HitFormulas.hitChance(15768, 12096), 1e-15);
	}

	@Test
	public void hitChanceWhenDefenceRollIsHigherOrEqual()
	{
		assertEquals(1000 / (2.0 * 2001), HitFormulas.hitChance(1000, 2000), 1e-15);
		assertEquals(500 / (2.0 * 501), HitFormulas.hitChance(500, 500), 1e-15);
		assertEquals(0, HitFormulas.hitChance(0, 0), 0);
	}

	@Test
	public void baseMaxHitRoundsHalfUp()
	{
		// Effective strength 108 (99 + 1 controlled + 8), whip strength 82: floor(0.5 + 108 * 146 / 640) = 25.
		assertEquals(25, HitFormulas.baseMaxHit(108, 82));
		// Accurate stance (no strength bonus): floor(0.5 + 107 * 146 / 640) = floor(24.909) = 24.
		assertEquals(24, HitFormulas.baseMaxHit(107, 82));
		// Exactly .5 rounds up: 10 * 96 = 960 -> 1.5 + 0.5 = 2.
		assertEquals(2, HitFormulas.baseMaxHit(10, 32));
	}

	@Test
	public void rollsMultiplyEffectiveLevelByBonusPlus64()
	{
		assertEquals(15768, HitFormulas.roll(108, 82));
		assertEquals(12096, HitFormulas.roll(135 + 9, 20));
		// A bonus below -64 would make the range negative.
		assertEquals(0, HitFormulas.roll(50, -70));
	}

	@Test
	public void dpsDividesByAttackInterval()
	{
		// Same case: 0.61640 * (25/2 + 1/26) / (4 * 0.6) = 3.2202910286492 (oracle and hand check agree).
		double expectedHit = HitFormulas.hitChance(15768, 12096) * (25 / 2.0 + 1.0 / 26);
		assertEquals(3.2202910286492, HitFormulas.dps(expectedHit, 4), 1e-12);
	}
}
