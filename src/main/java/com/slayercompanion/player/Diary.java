package com.slayercompanion.player;

import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import lombok.Value;

/**
 * One achievement diary tier.
 */
@Value
public class Diary
{
	DiaryRegion region;
	DiaryTier tier;
}
