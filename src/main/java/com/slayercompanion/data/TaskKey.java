package com.slayercompanion.data;

import java.util.OptionalInt;
import lombok.EqualsAndHashCode;

/**
 * Identity of a slayer task: the {@code SLAYER_TARGET} value, plus {@code SLAYER_TARGET_BOSSID} for boss sub-tasks.
 */
@EqualsAndHashCode
public final class TaskKey implements Comparable<TaskKey>
{
	/** Task id the game uses for "kill a boss" assignments. */
	public static final int BOSS_TASK_ID = 98;

	private static final int NO_SUBLIST = -1;

	private final int id;
	private final int bossSublistId;

	private TaskKey(int id, int bossSublistId)
	{
		this.id = id;
		this.bossSublistId = bossSublistId;
	}

	/** A task without a boss sub-list, including the generic boss task {@code (98, none)}. */
	public static TaskKey of(int id)
	{
		return new TaskKey(id, NO_SUBLIST);
	}

	public static TaskKey of(int id, OptionalInt bossSublistId)
	{
		return bossSublistId.isPresent() ? boss(id, bossSublistId.getAsInt()) : of(id);
	}

	public static TaskKey boss(int id, int bossSublistId)
	{
		if (bossSublistId < 0)
		{
			throw new IllegalArgumentException("boss sub-list id must not be negative: " + bossSublistId);
		}
		return new TaskKey(id, bossSublistId);
	}

	public int getId()
	{
		return id;
	}

	public OptionalInt getBossSublistId()
	{
		return bossSublistId == NO_SUBLIST ? OptionalInt.empty() : OptionalInt.of(bossSublistId);
	}

	@Override
	public int compareTo(TaskKey o)
	{
		int c = Integer.compare(id, o.id);
		return c != 0 ? c : Integer.compare(bossSublistId, o.bossSublistId);
	}

	@Override
	public String toString()
	{
		return bossSublistId == NO_SUBLIST ? "task " + id : "task " + id + "/" + bossSublistId;
	}
}
