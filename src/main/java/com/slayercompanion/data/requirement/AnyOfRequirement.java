package com.slayercompanion.data.requirement;

import com.google.common.collect.ImmutableList;
import lombok.Value;

/**
 * Met when any one of the nested requirements is met.
 */
@Value
public class AnyOfRequirement implements Requirement
{
	ImmutableList<Requirement> of;

	@Override
	public RequirementType getType()
	{
		return RequirementType.ANY_OF;
	}
}
