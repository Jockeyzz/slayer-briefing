package com.slayercompanion.gear;

import com.google.common.collect.ImmutableSet;
import lombok.Value;

/**
 * A hard constraint: at least one of these items must be worn (e.g. a protective item a task needs). Ids are
 * canonical equipment ids.
 */
@Value
public class RequiredItems
{
	ImmutableSet<Integer> anyOf;
	/** Shown to the player, e.g. "Protects against the wall beasts' grab". */
	String reason;
}
