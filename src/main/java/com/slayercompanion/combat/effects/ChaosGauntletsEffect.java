package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Chaos gauntlets: +3 to the base max hit of bolt spells (https://oldschool.runescape.wiki/w/Chaos_gauntlets,
 * https://oldschool.runescape.wiki/w/Maximum_magic_hit step 1).
 *
 * <p>Stage: magic base max hit, before the damage pool (and so before elemental weakness, which takes a share of it).
 */
final class ChaosGauntletsEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "chaos gauntlets";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.CHAOS_GAUNTLETS);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return Gear.wears(c, Effect.CHAOS_GAUNTLETS)
			&& Gear.standardSpell(c).map(s -> s.getName().endsWith(" Bolt")).orElse(false);
	}

	@Override
	public int magicBaseMaxHit(CombatContext c, int baseMaxHit)
	{
		return baseMaxHit + 3;
	}
}
