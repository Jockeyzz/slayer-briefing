package com.slayercompanion.combat;

import java.util.List;

/**
 * A special effect (gear bonus, set effect, monster rule) hooking into fixed stages of the DPS calculation.
 * Every hook returns its input unchanged by default, and each modifier floors its own result, which is how the wiki
 * applies stacked multipliers (https://oldschool.runescape.wiki/w/Maximum_melee_hit, step 3). Modifiers run in the
 * order the {@link ModifierSource} lists them, so that order is the floor order.
 *
 * <p>Stages, in calculation order:
 * <ol>
 * <li>{@link #effectiveAttackLevel} / {@link #effectiveStrengthLevel}: the level after prayer, style bonus and +8
 *     (magic: +9); void multiplies here. For magic this differs from https://oldschool.runescape.wiki/w/Damage_per_second/Magic
 *     step 2, which multiplies before the +9 (dps-formulas.md ambiguity A2). The wiki DPS calculator multiplies after
 *     it, as the melee/ranged formula does, so this follows that.</li>
 * <li>{@link #attackRoll}: the maximum attack roll (slayer helmet, salve, twisted bow, ...), then
 *     {@link #attackRollBonus}: flat additions after every multiplier (elemental weakness).</li>
 * <li>{@link #defenceRoll}: the monster's defence roll.</li>
 * <li>Magic only: {@link #magicBaseMaxHit} (flat additions such as chaos gauntlets) and
 *     {@link #magicDamagePermille} (contributions to the additive magic damage pool).</li>
 * <li>{@link #maxHit}: multipliers on the max hit, after the base (melee/ranged) or the magic damage pool.</li>
 * <li>{@link #postRoll}: turns each successful damage roll into weighted outcomes (damage reduction, procs).</li>
 * </ol>
 */
public interface DpsModifier
{
	/** Short id for the breakdown and logs. */
	String name();

	default int effectiveAttackLevel(CombatContext context, int level)
	{
		return level;
	}

	default int effectiveStrengthLevel(CombatContext context, int level)
	{
		return level;
	}

	default int attackRoll(CombatContext context, int roll)
	{
		return roll;
	}

	/**
	 * Added to the attack roll after all {@link #attackRoll} multipliers.
	 *
	 * @param base the attack roll before any modifier
	 */
	default int attackRollBonus(CombatContext context, int base)
	{
		return 0;
	}

	default int defenceRoll(CombatContext context, int roll)
	{
		return roll;
	}

	default int magicBaseMaxHit(CombatContext context, int baseMaxHit)
	{
		return baseMaxHit;
	}

	/** Added to the additive magic damage pool, in tenths of a percent. */
	default int magicDamagePermille(CombatContext context)
	{
		return 0;
	}

	/**
	 * @param base the base max hit the multipliers started from: melee/ranged base hit, or for magic the spell's base
	 *     after flat additions (elemental weakness adds a share of it)
	 */
	default int maxHit(CombatContext context, int maxHit, int base)
	{
		return maxHit;
	}

	/**
	 * Adds the outcomes of one successful hit to {@code out}. {@code hit} is the damage so far (a roll already raised
	 * from 0 to 1, then changed by earlier modifiers) with its probability; the outcomes added must carry that
	 * probability in total. The default passes the hit on unchanged.
	 */
	default void postRoll(CombatContext context, WeightedHit hit, List<WeightedHit> out)
	{
		out.add(hit);
	}
}
