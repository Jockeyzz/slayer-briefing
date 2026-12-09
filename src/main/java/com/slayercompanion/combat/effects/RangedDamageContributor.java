package com.slayercompanion.combat.effects;

import com.slayercompanion.combat.CombatContext;

/**
 * An effect whose ranged damage bonus adds up with the others' instead of multiplying (see
 * {@link RangedDamagePoolEffect}). Only asked when the effect applies.
 */
interface RangedDamageContributor extends ConditionalModifier
{
	/** Ranged damage bonus in percent. */
	int rangedDamagePercent(CombatContext context);
}
