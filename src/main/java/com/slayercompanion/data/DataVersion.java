package com.slayercompanion.data;

import com.google.common.collect.ImmutableMap;
import lombok.Value;

/**
 * Source revisions of the bundled data, from {@code data-version.json}; shown in the panel footer.
 */
@Value
public class DataVersion
{
	String dpsCalcCommit;
	String cacheRelease;
	String wikiFetchedAt;
	ImmutableMap<String, Integer> counts;
}
