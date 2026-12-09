package com.slayercompanion.advice;

import com.slayercompanion.data.TaskItem;
import java.util.Optional;
import lombok.Value;

/** Whether the player has what one of the task's item needs asks for. */
@Value
public class TaskItemStatus
{
	public enum Status
	{
		/** A worn option is owned; the recommended gear includes it. */
		WORN,
		/** A carried option is owned (for protection: one that works without wearing anything). */
		CARRIED,
		/** Not needed: the exemption (e.g. an achievement diary) is met. */
		EXEMPT,
		/** For WEAPON needs: the recommended gear can damage the monster. */
		SATISFIED,
		/** Nothing that satisfies it is owned. */
		MISSING,
	}

	TaskItem item;
	Status status;
	/** The owned item that satisfies it, when one does. */
	Optional<Integer> ownedItemId;

	public boolean isMissing()
	{
		return status == Status.MISSING;
	}
}
