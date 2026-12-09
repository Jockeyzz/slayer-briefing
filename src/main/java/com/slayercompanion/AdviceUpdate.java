package com.slayercompanion;

import com.slayercompanion.advice.TaskAdvice;
import java.util.Optional;
import lombok.NonNull;
import lombok.Value;

/** What {@link AdviceUpdater} hands its sink: the newest advice, or why there is none. */
@Value
public class AdviceUpdate
{
	public enum Status
	{
		/** Logged out or no task: nothing to advise. */
		IDLE,
		/** A task is active and its advice is being worked out (or waits for data/profile). */
		COMPUTING,
		/** {@code advice} is current. */
		READY,
		/** The bundled data failed to load; no advice until the plugin is fixed. */
		DATA_FAILED,
		/** Building the advice threw; logged once. */
		FAILED,
	}

	public static final AdviceUpdate IDLE = new AdviceUpdate(Status.IDLE, Optional.empty());

	@NonNull
	Status status;
	/** READY: the advice; COMPUTING: the previous advice for the same task, if any. */
	@NonNull
	Optional<TaskAdvice> advice;

	static AdviceUpdate of(Status status)
	{
		return new AdviceUpdate(status, Optional.empty());
	}

	static AdviceUpdate ready(TaskAdvice advice)
	{
		return new AdviceUpdate(Status.READY, Optional.of(advice));
	}
}
