package com.slayercompanion.config;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Potion;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Melee potion the DPS calculation assumes (config). A calculation input, never advice. */
@Getter
@RequiredArgsConstructor
public enum MeleeBoost
{
	NONE("None", ImmutableSet.of()),
	REGULAR("Attack + strength potion", ImmutableSet.of(Potion.ATTACK, Potion.STRENGTH)),
	SUPER("Super combat potion", ImmutableSet.of(Potion.SUPER_COMBAT));

	private final String label;
	private final ImmutableSet<Potion> potions;

	@Override
	public String toString()
	{
		return label;
	}
}
