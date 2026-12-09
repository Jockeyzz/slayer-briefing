package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.MonsterAttribute;
import java.util.Set;

/**
 * Leaf-bladed battleaxe against turoth and kurask (the {@code leafy} attribute): +17.5% damage, "stacking with the
 * Slayer helmet" (https://oldschool.runescape.wiki/w/Leaf-bladed_battleaxe).
 *
 * <p>Stage: max hit after the slayer helmet, multiplying with it (dps-formulas.md A7). Whether it can damage
 * the target at all is {@link DamageRules}' job.
 */
final class LeafBladedBattleaxeEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "leaf-bladed battleaxe";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.LEAF_BLADED_BATTLEAXE);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.MELEE && Gear.target(c, MonsterAttribute.LEAFY)
			&& Gear.wields(c, Effect.LEAF_BLADED_BATTLEAXE);
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return Gear.scale(maxHit, 1175, 1000);
	}
}
