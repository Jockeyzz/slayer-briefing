package com.slayercompanion.combat;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.CombatStyle;
import java.util.Optional;
import lombok.Value;

/**
 * Outcome of one DPS calculation. When {@link #getUnsupportedReason()} is present the loadout could not be
 * evaluated (e.g. a powered staff whose built-in spell is not modelled) and all numbers are zero.
 */
@Value
public class DpsResult
{
	Optional<String> unsupportedReason;
	CombatStyle combatStyle;
	AttackType attackType;
	/** Largest damage one hit can deal, after post-roll modifiers and the monster's flat armour. */
	int maxHit;
	/** Chance that an attack hits, 0..1. */
	double accuracy;
	int attackSpeedTicks;
	/** Expected damage per attack, including misses. */
	double expectedHit;
	double dps;
	Breakdown breakdown;

	public boolean isSupported()
	{
		return !unsupportedReason.isPresent();
	}

	static DpsResult unsupported(String reason, CombatStyle combatStyle, AttackType attackType)
	{
		return new DpsResult(Optional.of(reason), combatStyle, attackType, 0, 0, 0, 0, 0, Breakdown.EMPTY);
	}

	/**
	 * Intermediate values, for debugging and tooltips.
	 */
	@Value
	public static class Breakdown
	{
		static final Breakdown EMPTY = new Breakdown(0, 0, 0, 0, 0, 0, 0, ImmutableList.of());

		/** Effective attack / ranged attack / magic level, after modifiers. */
		int effectiveAccuracyLevel;
		/** Effective strength / ranged strength level after modifiers; 0 for magic. */
		int effectiveDamageLevel;
		/** Attack bonus of the attack type used. */
		int attackBonus;
		/** Strength or ranged strength bonus; magic damage pool in tenths of a percent for magic. */
		int damageBonus;
		int attackRoll;
		int defenceRoll;
		/**
		 * Max hit before {@link DpsModifier#maxHit} multipliers and flat armour (for magic: after the magic damage
		 * pool).
		 */
		int baseMaxHit;
		ImmutableList<String> modifiers;
	}
}
