package com.slayercompanion.task;

import java.util.Optional;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.Value;

/**
 * What {@link SlayerTaskTracker} currently knows: logged out, logged in without a task, or a task.
 */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TaskState
{
	public enum Status
	{
		/** Not logged in, or the tracker has not read the game yet. */
		LOGGED_OUT,
		/** Logged in and {@code SLAYER_COUNT} is 0: no task, or the task was just completed. */
		NO_TASK,
		ACTIVE,
	}

	public static final TaskState LOGGED_OUT = new TaskState(Status.LOGGED_OUT, Optional.empty());
	public static final TaskState NO_TASK = new TaskState(Status.NO_TASK, Optional.empty());

	@NonNull
	Status status;
	/** Present exactly when {@link #status} is {@link Status#ACTIVE}. */
	@NonNull
	Optional<SlayerTask> task;

	public static TaskState active(@NonNull SlayerTask task)
	{
		return new TaskState(Status.ACTIVE, Optional.of(task));
	}
}
