package com.slayercompanion.combat;

import java.util.Collections;
import java.util.List;

/**
 * Chooses the modifiers that apply to one calculation, in application order. {@code effects.EffectModifierSource} is the
 * full implementation.
 */
@FunctionalInterface
public interface ModifierSource
{
	/** No special effects: the base formulas only. */
	ModifierSource NONE = context -> Collections.emptyList();

	List<DpsModifier> modifiersFor(CombatContext context);
}
