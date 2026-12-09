package com.slayercompanion.location;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.Location;
import java.util.Optional;
import lombok.Value;

/**
 * One location for the task with how the player stands with it.
 */
@Value
public class LocationOption
{
	public enum Reach
	{
		/** Access and at least one route are met. */
		REACHABLE,
		/** Nothing is known to be missing, but a requirement could not be checked, or no route is curated yet. */
		UNCERTAIN,
		/** Something is missing; see {@link #getMissing()}. */
		UNREACHABLE,
	}

	Location location;
	Reach reach;
	/** The fastest route the player can use (or may be able to, for UNCERTAIN); empty when none. */
	Optional<RouteOption> bestRoute;
	/** Every curated route, fastest first, with its requirement result. */
	ImmutableList<RouteOption> routes;
	/** Why the location is unreachable or uncertain, in words the UI can show. */
	ImmutableList<String> missing;
}
