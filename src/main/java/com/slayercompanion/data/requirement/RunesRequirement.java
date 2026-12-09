package com.slayercompanion.data.requirement;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.Spell.RuneCost;
import lombok.Value;

/**
 * Runes for one cast of a non-combat spell such as a teleport (JSON type {@code runes}). Combination runes, the
 * rune pouch and rune-providing staves count, as for combat spells.
 */
@Value
public class RunesRequirement implements Requirement
{
	ImmutableList<RuneCost> runes;

	@Override
	public RequirementType getType()
	{
		return RequirementType.RUNES;
	}
}
