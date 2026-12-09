package com.slayercompanion.location;

import com.google.common.collect.ImmutableList;
import java.util.Optional;
import lombok.Value;

/**
 * Locations for a task: reachable ones ranked (best first), then the rest with what is missing.
 */
@Value
public class LocationAdvice
{
	/** REACHABLE then UNCERTAIN options, ranked. */
	ImmutableList<LocationOption> reachable;
	/** UNREACHABLE options, in data order. */
	ImmutableList<LocationOption> unreachable;
	/** Explanations that concern the task as a whole (no curated locations, Konar area not curated, ...). */
	ImmutableList<String> notes;

	/** The best location the player can certainly reach. */
	public Optional<LocationOption> best()
	{
		return reachable.stream().filter(o -> o.getReach() == LocationOption.Reach.REACHABLE).findFirst();
	}
}
