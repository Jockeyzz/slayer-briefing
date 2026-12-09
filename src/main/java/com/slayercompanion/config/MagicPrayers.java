package com.slayercompanion.config;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Prayer;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Magic prayer the DPS calculation assumes (config). A calculation input the player chooses, never advice. */
@Getter
@RequiredArgsConstructor
public enum MagicPrayers
{
	NONE("None", ImmutableSet.of()),
	MYSTIC_WILL("Mystic Will", ImmutableSet.of(Prayer.MYSTIC_WILL)),
	MYSTIC_LORE("Mystic Lore", ImmutableSet.of(Prayer.MYSTIC_LORE)),
	MYSTIC_MIGHT("Mystic Might", ImmutableSet.of(Prayer.MYSTIC_MIGHT)),
	MYSTIC_VIGOUR("Mystic Vigour", ImmutableSet.of(Prayer.MYSTIC_VIGOUR)),
	AUGURY("Augury", ImmutableSet.of(Prayer.AUGURY));

	private final String label;
	private final ImmutableSet<Prayer> prayers;

	@Override
	public String toString()
	{
		return label;
	}
}
