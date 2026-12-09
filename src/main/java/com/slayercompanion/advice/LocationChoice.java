package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.location.LocationAdvice;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.location.RouteOption;
import java.util.Optional;
import lombok.Value;

/**
 * The location shown to the player, with why it may not be certain ({@link #caveats}) rather than no location.
 */
@Value
public class LocationChoice
{
	LocationAdvice advice;
	/**
	 * The chosen location, if any. Usually the best REACHABLE one; else the first UNCERTAIN one; else (warning
	 * NO_ROUTE) an UNREACHABLE one whose own requirements are met but none of whose routes the player can use.
	 */
	Optional<LocationOption> chosen;
	/** The route to show: the chosen location's best route, unless the player cannot use it. */
	Optional<RouteOption> route;
	/** What could not be checked, or which routes are missing; empty when the chosen location is REACHABLE. */
	ImmutableList<String> caveats;
	/** True when cannon supplies are listed for it (cannon allowed, owned and possible here). */
	boolean cannonSuggested;
	/** True when burst runes are listed for it (bursting allowed, castable and good here). */
	boolean burstSuggested;

	/** Other places the player can go, without the chosen one. */
	public ImmutableList<LocationOption> alternatives()
	{
		ImmutableList.Builder<LocationOption> out = ImmutableList.builder();
		for (LocationOption o : advice.getReachable())
		{
			if (!chosen.isPresent() || o != chosen.get())
			{
				out.add(o);
			}
		}
		return out.build();
	}
}
