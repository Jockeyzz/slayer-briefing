package com.slayercompanion.combat.effects;

import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.DpsModifier;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * A {@link DpsModifier} that knows when it applies and which equipment effect tags it implements.
 */
interface ConditionalModifier extends DpsModifier
{
	boolean appliesTo(CombatContext context);

	/** Effect tags this modifier implements (empty for monster-side rules). */
	Set<Effect> tags();
}
