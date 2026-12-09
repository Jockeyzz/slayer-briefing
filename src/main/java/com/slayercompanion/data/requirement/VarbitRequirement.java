package com.slayercompanion.data.requirement;

import lombok.Value;

/**
 * A named varbit holding a value (JSON type {@code unlock}), e.g. a slayer reward toggle.
 */
@Value
public class VarbitRequirement implements Requirement
{
	/** Name of a RuneLite {@code gameval.VarbitID} constant; resolved where varbits are read. */
	String varbit;
	int value;

	@Override
	public RequirementType getType()
	{
		return RequirementType.UNLOCK;
	}
}
