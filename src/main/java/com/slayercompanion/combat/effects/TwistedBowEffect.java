package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.MonsterAttribute;
import java.util.Set;

/**
 * Twisted bow (https://oldschool.runescape.wiki/w/Twisted_bow). With m = the higher of the target's Magic level and
 * magic attack bonus, capped at 250 (350 inside the Chambers of Xeric, i.e. against {@code xerician} monsters):
 * accuracy% = 140 + (3m - 10)/100 - (3m/10 - 100)^2/100, clamped to [0, 140]; damage% = 250 + (3m - 14)/100 -
 * (3m/10 - 140)^2/100, clamped to [0, 250]; 100% leaves a hit unchanged.
 *
 * <p>Stage: attack roll and max hit, after the slayer helmet / salve (it multiplies with them). Each term is floored,
 * as below; the wiki leaves this open (dps-formulas.md A10), so it was matched to the osrs-dps-calc reference
 * calculator used in tests.
 */
final class TwistedBowEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "twisted bow";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.TWISTED_BOW);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.RANGED && Gear.wields(c, Effect.TWISTED_BOW);
	}

	private static int magic(CombatContext c)
	{
		int cap = Gear.target(c, MonsterAttribute.XERICIAN) ? 350 : 250;
		int m = Math.max(c.getMonster().getSkills().getMagic(), c.getMonster().getOffence().getMagic());
		return Math.min(cap, m);
	}

	static int accuracyPercent(int m)
	{
		int t = 3 * m / 10 - 100;
		return clamp(140 + (3 * m - 10) / 100 - t * t / 100, 140);
	}

	static int damagePercent(int m)
	{
		int t = 3 * m / 10 - 140;
		return clamp(250 + (3 * m - 14) / 100 - t * t / 100, 250);
	}

	private static int clamp(int value, int max)
	{
		return Math.max(0, Math.min(max, value));
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.scale(roll, accuracyPercent(magic(c)), 100);
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return Gear.scale(maxHit, damagePercent(magic(c)), 100);
	}
}
