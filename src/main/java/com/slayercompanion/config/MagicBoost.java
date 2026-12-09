package com.slayercompanion.config;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Potion;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Magic boost the DPS calculation assumes (config). A calculation input, never advice. */
@Getter
@RequiredArgsConstructor
public enum MagicBoost
{
	NONE("None", ImmutableSet.of()),
	MAGIC_POTION("Magic potion", ImmutableSet.of(Potion.MAGIC)),
	IMBUED_HEART("Imbued heart", ImmutableSet.of(Potion.IMBUED_HEART)),
	SATURATED_HEART("Saturated heart", ImmutableSet.of(Potion.SATURATED_HEART));

	private final String label;
	private final ImmutableSet<Potion> potions;

	@Override
	public String toString()
	{
		return label;
	}
}
