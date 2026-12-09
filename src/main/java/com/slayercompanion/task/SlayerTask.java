package com.slayercompanion.task;

import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskKey;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * The player's current slayer task as read from the game (snapshot for the pure core).
 * Built by {@link SlayerTaskTracker} on the client thread; see {@code docs/research/slayer-task-detection.md}.
 */
@Value
@Builder(toBuilder = true)
public class SlayerTask
{
	/** {@code SLAYER_TARGET}, plus {@code SLAYER_TARGET_BOSSID} for boss tasks. */
	@NonNull
	TaskKey key;
	/** Name from the game's SlayerTask DB row; shown even when our data lacks the task. */
	@NonNull
	String name;
	/**
	 * Our bundled definition of the task. Empty means "unknown task": the game reported a task our data does not
	 * have (or names it differently), so no advice may be built for it.
	 */
	@NonNull
	@Builder.Default
	Optional<SlayerTaskDef> definition = Optional.empty();
	/** {@code SLAYER_COUNT}; always positive (no task otherwise). */
	int remaining;
	/** {@code SLAYER_COUNT_ORIGINAL} including any modifier, when known. */
	@NonNull
	@Builder.Default
	OptionalInt initialAmount = OptionalInt.empty();
	/** From varbit {@code SLAYER_MASTER}; empty if the value maps to no known master. */
	@NonNull
	@Builder.Default
	Optional<SlayerMaster> master = Optional.empty();
	/** Konar's assigned area ({@code SLAYER_AREA}), when set. */
	@NonNull
	@Builder.Default
	OptionalInt konarAreaId = OptionalInt.empty();

	public boolean isKnown()
	{
		return definition.isPresent();
	}
}
