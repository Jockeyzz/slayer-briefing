package com.slayercompanion.items;

import com.google.common.collect.ImmutableMap;
import java.time.Instant;
import lombok.NonNull;
import lombok.Value;

/**
 * The bank as last seen: item id → quantity (ids as {@code ItemManager#canonicalize} returns them, placeholders
 * dropped) and when it was captured.
 */
@Value
public class BankSnapshot
{
	@NonNull
	Instant capturedAt;
	@NonNull
	ImmutableMap<Integer, Integer> items;
}
