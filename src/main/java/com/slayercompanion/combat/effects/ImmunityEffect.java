package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.WeightedHit;
import com.slayercompanion.data.Effect;
import java.util.List;
import java.util.Set;

/**
 * Applies {@link DamageRules#canDamage}: when the loadout cannot damage the target, every successful hit deals 0. Also
 * owns the tags that only matter for that rule (leaf-bladed weapons, broad ammunition).
 *
 * <p>Stage: post-roll, last, so no proc can bring damage back.
 */
final class ImmunityEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "immune";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.LEAF_BLADED, Effect.BROAD_AMMO);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return !DamageRules.canDamage(c.getLoadout(), c.getMonster());
	}

	@Override
	public void postRoll(CombatContext c, WeightedHit hit, List<WeightedHit> out)
	{
		out.add(new WeightedHit(hit.getProbability(), 0));
	}
}
