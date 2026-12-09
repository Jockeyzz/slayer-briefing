package com.slayercompanion.combat;

/**
 * The style-independent formulas: hit chance, damage rolls and DPS.
 */
final class HitFormulas
{
	/** One game tick in seconds (https://oldschool.runescape.wiki/w/Attack_speed). */
	static final double TICK_SECONDS = 0.6;

	private HitFormulas()
	{
	}

	/**
	 * Chance to hit (https://oldschool.runescape.wiki/w/Damage_per_second/Melee step 7, same on the Ranged and
	 * Magic pages): both sides roll uniformly in [0, roll] and the attacker hits on a strictly greater roll.
	 */
	static double hitChance(int attackRoll, int defenceRoll)
	{
		if (attackRoll > defenceRoll)
		{
			return 1 - (defenceRoll + 2.0) / (2.0 * (attackRoll + 1));
		}
		return attackRoll / (2.0 * (defenceRoll + 1));
	}

	/**
	 * Melee/ranged base max hit: floor(0.5 + effective level * (bonus + 64) / 640)
	 * (https://oldschool.runescape.wiki/w/Maximum_melee_hit, https://oldschool.runescape.wiki/w/Maximum_ranged_hit),
	 * computed as floor((eff * (bonus + 64) + 320) / 640) to stay exact in integers.
	 */
	static int baseMaxHit(int effectiveLevel, int strengthBonus)
	{
		return Math.max(0, Math.floorDiv(effectiveLevel * (strengthBonus + 64) + 320, 640));
	}

	/**
	 * Attack or defence roll: effective level * (bonus + 64). A bonus below -64 would give a negative roll; it is
	 * clamped to 0 because a roll is a range [0, roll] (the wiki formulas never produce one below 0 in practice).
	 */
	static int roll(int effectiveLevel, int bonus)
	{
		return Math.max(0, effectiveLevel * (bonus + 64));
	}

	/** floor(value * percent / 100) for non-negative values. */
	static int percent(int value, int percent)
	{
		return value * percent / 100;
	}

	static double dps(double expectedHit, int attackSpeedTicks)
	{
		return expectedHit / (attackSpeedTicks * TICK_SECONDS);
	}
}
