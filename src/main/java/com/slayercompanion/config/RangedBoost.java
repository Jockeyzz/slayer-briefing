package com.slayercompanion.config;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Potion;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Ranged potion the DPS calculation assumes (config). A calculation input, never advice. */
@Getter
@RequiredArgsConstructor
public enum RangedBoost
{
	NONE("None", ImmutableSet.of()),
	RANGING("Ranging potion", ImmutableSet.of(Potion.RANGING));

	private final String label;
	private final ImmutableSet<Potion> potions;

	@Override
	public String toString()
	{
		return label;
	}
}
