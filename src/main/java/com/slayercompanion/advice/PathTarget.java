package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import lombok.Value;

/**
 * One tile the Shortest Path plugin may path to for the task, with the items the player should bring
 * (Shortest Path routes through a bank first when they are only in the bank). Plain values: the adapter turns them
 * into RuneLite types.
 */
@Value
public class PathTarget
{
	int x;
	int y;
	int plane;
	/** The location it belongs to ({@code Location#getId()}). */
	String locationId;
	/** Every group is needed; a group is "any one of these item ids, at least this quantity". */
	ImmutableList<ImmutableMap<Integer, Integer>> requirements;
}
