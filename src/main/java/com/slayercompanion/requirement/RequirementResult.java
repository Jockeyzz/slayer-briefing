package com.slayercompanion.requirement;

import com.google.common.collect.ImmutableList;
import lombok.Value;

/**
 * Outcome of a requirement check. {@code reasons} says, in words the UI can show, what is missing (UNMET) or
 * cannot be told (UNKNOWN); it is empty when MET.
 */
@Value
public class RequirementResult
{
	public static final RequirementResult MET = new RequirementResult(RequirementStatus.MET, ImmutableList.of());

	RequirementStatus status;
	ImmutableList<String> reasons;

	static RequirementResult unmet(String reason)
	{
		return new RequirementResult(RequirementStatus.UNMET, ImmutableList.of(reason));
	}

	static RequirementResult unknown(String reason)
	{
		return new RequirementResult(RequirementStatus.UNKNOWN, ImmutableList.of(reason));
	}

	public boolean isMet()
	{
		return status == RequirementStatus.MET;
	}
}
