package com.slayercompanion.config;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Prayer;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Melee prayers the DPS calculation assumes (config). A calculation input the player chooses, never advice: the
 * plugin does not recommend prayers (Jagex's third-party client guidelines). Accuracy and strength prayers of one
 * tier are paired because they are used together.
 */
@Getter
@RequiredArgsConstructor
public enum MeleePrayers
{
	NONE("None", ImmutableSet.of()),
	TIER_1("Clarity + Burst of Strength", ImmutableSet.of(Prayer.CLARITY_OF_THOUGHT, Prayer.BURST_OF_STRENGTH)),
	TIER_2("Improved Reflexes + Superhuman", ImmutableSet.of(Prayer.IMPROVED_REFLEXES,
		Prayer.SUPERHUMAN_STRENGTH)),
	TIER_3("Incredible Reflexes + Ultimate", ImmutableSet.of(Prayer.INCREDIBLE_REFLEXES,
		Prayer.ULTIMATE_STRENGTH)),
	CHIVALRY("Chivalry", ImmutableSet.of(Prayer.CHIVALRY)),
	PIETY("Piety", ImmutableSet.of(Prayer.PIETY));

	private final String label;
	private final ImmutableSet<Prayer> prayers;

	@Override
	public String toString()
	{
		return label;
	}
}
