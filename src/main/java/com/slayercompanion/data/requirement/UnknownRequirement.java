package com.slayercompanion.data.requirement;

import lombok.Value;

/**
 * A requirement the sources mention but do not state in a checkable form.
 */
@Value
public class UnknownRequirement implements Requirement
{
	/** Why the requirement could not be stated precisely. */
	String note;

	@Override
	public RequirementType getType()
	{
		return RequirementType.UNKNOWN;
	}
}
