package com.slayercompanion.location;

import com.slayercompanion.data.Location;
import com.slayercompanion.data.TravelMethod;
import com.slayercompanion.requirement.RequirementResult;
import lombok.Value;

/**
 * A route to a location with the player's standing for its travel method.
 */
@Value
public class RouteOption
{
	TravelMethod method;
	Location.Route route;
	RequirementResult access;

	/** Estimated seconds: the teleport(s) plus the walk legs that have wiki coordinates. */
	public double totalSeconds()
	{
		return method.getCastSeconds() + route.getWalkSeconds();
	}

	/**
	 * A "walk from &lt;town&gt;" route: its estimate starts at the town and leaves out getting there, so it ranks after
	 * every teleport route.
	 */
	public boolean isWalk()
	{
		return method.getKind() == TravelMethod.Kind.WALK;
	}

	/** Whether the estimate can be compared with other routes (see {@link Location.Route#isSurfaceComplete()}). */
	public boolean isTimed()
	{
		return route.isSurfaceComplete();
	}

	/** False when part of the walk (usually inside a dungeon) is not in the estimate. */
	public boolean isEstimateComplete()
	{
		return route.isWalkComplete();
	}
}
