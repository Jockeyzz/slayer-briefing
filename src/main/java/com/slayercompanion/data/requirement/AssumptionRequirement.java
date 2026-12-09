package com.slayercompanion.data.requirement;

import lombok.Value;

/**
 * Met when the player has stated the {@link Assumption} in the config (JSON type {@code assumption}).
 */
@Value
public class AssumptionRequirement implements Requirement
{
	Assumption assumption;

	@Override
	public RequirementType getType()
	{
		return RequirementType.ASSUMPTION;
	}
}
