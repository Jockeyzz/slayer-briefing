package com.slayercompanion.data.requirement;

import lombok.Value;

/**
 * A minimum combat level.
 */
@Value
public class CombatLevelRequirement implements Requirement
{
	int level;

	@Override
	public RequirementType getType()
	{
		return RequirementType.COMBAT;
	}
}
