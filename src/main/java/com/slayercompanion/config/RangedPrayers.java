package com.slayercompanion.config;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Prayer;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Ranged prayer the DPS calculation assumes (config). A calculation input the player chooses, never advice. */
@Getter
@RequiredArgsConstructor
public enum RangedPrayers
{
	NONE("None", ImmutableSet.of()),
	SHARP_EYE("Sharp Eye", ImmutableSet.of(Prayer.SHARP_EYE)),
	HAWK_EYE("Hawk Eye", ImmutableSet.of(Prayer.HAWK_EYE)),
	EAGLE_EYE("Eagle Eye", ImmutableSet.of(Prayer.EAGLE_EYE)),
	DEADEYE("Deadeye", ImmutableSet.of(Prayer.DEADEYE)),
	RIGOUR("Rigour", ImmutableSet.of(Prayer.RIGOUR));

	private final String label;
	private final ImmutableSet<Prayer> prayers;

	@Override
	public String toString()
	{
		return label;
	}
}
