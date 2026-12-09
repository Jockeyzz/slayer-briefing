package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Crystal armour with a crystal bow or bow of Faerdhinen (https://oldschool.runescape.wiki/w/Crystal_armour): helm
 * +5% accuracy / +2.5% damage, body +15% / +7.5%, legs +10% / +5%; the pieces add up (full set +30% / +15%).
 *
 * <p>Stage: attack roll and max hit, before the slayer helmet / salve. The wiki's 1.15 x 1.125 example for the imbued
 * slayer helmet with body and legs says they multiply. Crystal is floored first, matching the osrs-dps-calc reference
 * calculator used in tests.
 */
final class CrystalArmourEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "crystal armour";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.CRYSTAL_HELM, Effect.CRYSTAL_BODY, Effect.CRYSTAL_LEGS, Effect.CRYSTAL_BOW);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.RANGED && Gear.wields(c, Effect.CRYSTAL_BOW) && accuracyPercent(c) > 0;
	}

	private static int accuracyPercent(CombatContext c)
	{
		return (Gear.wears(c, Effect.CRYSTAL_HELM) ? 5 : 0) + (Gear.wears(c, Effect.CRYSTAL_BODY) ? 15 : 0)
			+ (Gear.wears(c, Effect.CRYSTAL_LEGS) ? 10 : 0);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.scale(roll, 100 + accuracyPercent(c), 100);
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		// Damage is half the accuracy bonus for every piece, so half the summed percentage in tenths.
		return Gear.scale(maxHit, 1000 + accuracyPercent(c) * 5, 1000);
	}
}
