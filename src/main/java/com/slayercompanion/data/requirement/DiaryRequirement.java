package com.slayercompanion.data.requirement;

import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import lombok.Value;

/**
 * A completed achievement diary tier.
 */
@Value
public class DiaryRequirement implements Requirement
{
	DiaryRegion region;
	DiaryTier tier;

	@Override
	public RequirementType getType()
	{
		return RequirementType.DIARY;
	}
}
