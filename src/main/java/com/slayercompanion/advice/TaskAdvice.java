package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.TaskInfo;
import java.util.Optional;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * Everything the overlay and panel show for the current task, computed once off the client thread and rendered
 * as is. Optional parts are empty only together with a {@link AdviceWarning} that says why (unknown task, no
 * monster data, no location, nothing that can damage the monster), so the UI can always print either a value or
 * an explicit reason.
 *
 * <p>There is intentionally no prayer field: the plugin never recommends a prayer (Jagex's third-party client
 * guidelines). A test enforces this.
 */
@Value
@Builder(toBuilder = true)
public class TaskAdvice
{
	@NonNull
	TaskHeader header;
	/** The monster variant the advice is computed for (at the chosen location when known). */
	@NonNull
	@Builder.Default
	Optional<Monster> monster = Optional.empty();
	@NonNull
	@Builder.Default
	Optional<ThreatSummary> threat = Optional.empty();
	@NonNull
	@Builder.Default
	Optional<WeaknessSummary> weakness = Optional.empty();
	@NonNull
	@Builder.Default
	Optional<GearAdvice> gear = Optional.empty();
	@NonNull
	@Builder.Default
	Optional<LocationChoice> location = Optional.empty();
	@NonNull
	@Builder.Default
	ImmutableList<TaskItemStatus> taskItems = ImmutableList.of();
	@NonNull
	@Builder.Default
	ImmutableList<InventoryItem> inventory = ImmutableList.of();
	@NonNull
	@Builder.Default
	ImmutableList<TaskInfo.Note> tips = ImmutableList.of();
	@NonNull
	@Builder.Default
	ImmutableList<AdviceWarning> warnings = ImmutableList.of();
	/**
	 * Where a Shortest Path path for the task may end ({@link PathTargets}): spots of the chosen location and of the
	 * other places offered, each tagged with its location; empty when none of them is mapped.
	 */
	@NonNull
	@Builder.Default
	ImmutableList<PathTarget> pathTargets = ImmutableList.of();
	/** The resolved ironman mode the advice was built with. */
	boolean ironman;

	/** The path targets of one location; empty when it has no mapped spot. */
	public ImmutableList<PathTarget> pathTargets(String locationId)
	{
		return pathTargets.stream().filter(t -> t.getLocationId().equals(locationId))
			.collect(ImmutableList.toImmutableList());
	}

	/** The location a path goes to by default (the chosen one), if it has a mapped spot. */
	public Optional<String> defaultPathLocation()
	{
		return location.flatMap(LocationChoice::getChosen).map(o -> o.getLocation().getId())
			.filter(id -> !pathTargets(id).isEmpty());
	}

	public boolean hasWarning(AdviceWarning.Kind kind)
	{
		return warnings.stream().anyMatch(w -> w.getKind() == kind);
	}

	public boolean isKnownTask()
	{
		return !hasWarning(AdviceWarning.Kind.UNKNOWN_TASK);
	}
}
