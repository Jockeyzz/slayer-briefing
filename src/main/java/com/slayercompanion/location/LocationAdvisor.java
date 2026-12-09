package com.slayercompanion.location;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.TravelMethod;
import com.slayercompanion.data.TriState;
import com.slayercompanion.location.LocationOption.Reach;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementResult;
import com.slayercompanion.requirement.RequirementStatus;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Answers "where is the fastest place for me to kill this, and how do I get there?". Pure.
 *
 * <p>Rules, in order:
 * <ul>
 * <li>Konar's assigned area pins the location: only locations curated with that area are considered.</li>
 * <li>Krystilia: "Only kills within the Wilderness count towards her tasks"
 * (https://oldschool.runescape.wiki/w/Krystilia), so only Wilderness locations are reachable. Other masters:
 * Wilderness locations are only suggested when the config allows it.</li>
 * <li>A location is REACHABLE when its access requirements and at least one route's travel method are met;
 * UNCERTAIN when nothing is known to be missing but something could not be checked or no route is curated.</li>
 * <li>Ranking: REACHABLE before UNCERTAIN; when the player uses a cannon (or bursts), locations where the wiki
 * says that is possible come first, because those methods change kill speed far more than travel time does;
 * then locations reached by a teleport before those only walked to ("walk from &lt;town&gt;" leaves out getting to
 * the town); then locations with a timed route (every surface leg on a wiki map) before those without; then estimated
 * total seconds; then more spawns.</li>
 * </ul>
 */
public final class LocationAdvisor
{
	static final String WILDERNESS_OFF = "Wilderness location: not suggested (enable Wilderness locations in the "
		+ "config)";
	static final String KRYSTILIA_ONLY_WILDERNESS = "Krystilia's tasks only count kills in the Wilderness";

	private final GameData data;

	public LocationAdvisor(GameData data)
	{
		this.data = data;
	}

	public LocationAdvice advise(LocationRequest request)
	{
		List<String> notes = new ArrayList<>();
		List<Location> candidates = new ArrayList<>(data.locations(request.getTask()));
		if (candidates.isEmpty())
		{
			notes.add("No location data for this task");
		}
		if (request.getKonarAreaId().isPresent())
		{
			int area = request.getKonarAreaId().getAsInt();
			candidates.removeIf(l -> !l.getKonarAreaId().isPresent() || l.getKonarAreaId().getAsInt() != area);
			if (candidates.isEmpty())
			{
				notes.add("No location data for Konar's assigned area"
					+ data.konarArea(area).map(a -> " (" + a.getName() + ")").orElse(""));
			}
		}

		boolean krystilia = request.getMaster().map(m -> m == SlayerMaster.KRYSTILIA).orElse(false);
		List<LocationOption> reachable = new ArrayList<>();
		List<LocationOption> unreachable = new ArrayList<>();
		for (Location location : candidates)
		{
			LocationOption option = evaluate(location, request, krystilia);
			(option.getReach() == Reach.UNREACHABLE ? unreachable : reachable).add(option);
		}
		reachable.sort(ranking(request.getOptions()));
		return new LocationAdvice(ImmutableList.copyOf(reachable), ImmutableList.copyOf(unreachable),
			ImmutableList.copyOf(notes));
	}

	private LocationOption evaluate(Location location, LocationRequest request, boolean krystilia)
	{
		List<RouteOption> routes = new ArrayList<>();
		for (Location.Route route : location.getTravel())
		{
			TravelMethod method = data.travelMethod(route.getMethodId())
				.orElseThrow(() -> new IllegalStateException("unchecked travel method " + route.getMethodId()));
			routes.add(new RouteOption(method, route,
				RequirementEvaluator.all(method.getRequirements(), request.getContext())));
		}
		routes.sort(Comparator.comparing(RouteOption::isWalk).thenComparing((RouteOption r) -> !r.isTimed())
			.thenComparingDouble(RouteOption::totalSeconds));
		ImmutableList<RouteOption> allRoutes = ImmutableList.copyOf(routes);

		if (krystilia && !location.isWilderness())
		{
			return unreachable(location, allRoutes, ImmutableList.of(KRYSTILIA_ONLY_WILDERNESS));
		}
		if (!krystilia && location.isWilderness() && !request.getOptions().isAllowWilderness())
		{
			return unreachable(location, allRoutes, ImmutableList.of(WILDERNESS_OFF));
		}

		RequirementResult access = RequirementEvaluator.all(location.getRequirements(), request.getContext());
		if (access.getStatus() == RequirementStatus.UNMET)
		{
			return unreachable(location, allRoutes, access.getReasons());
		}
		Optional<RouteOption> met = first(allRoutes, RequirementStatus.MET);
		Optional<RouteOption> unknown = first(allRoutes, RequirementStatus.UNKNOWN);
		List<String> missing = new ArrayList<>(access.getReasons());
		if (allRoutes.isEmpty())
		{
			missing.add("No route curated yet");
			return new LocationOption(location, Reach.UNCERTAIN, Optional.empty(), allRoutes,
				ImmutableList.copyOf(missing));
		}
		if (!met.isPresent() && !unknown.isPresent())
		{
			for (RouteOption r : allRoutes)
			{
				missing.add(r.getMethod().getName() + ": " + String.join("; ", r.getAccess().getReasons()));
			}
			return unreachable(location, allRoutes, ImmutableList.copyOf(missing));
		}
		if (met.isPresent() && access.isMet())
		{
			return new LocationOption(location, Reach.REACHABLE, met, allRoutes, ImmutableList.of());
		}
		Optional<RouteOption> best = met.isPresent() ? met : unknown;
		if (!met.isPresent())
		{
			missing.addAll(best.get().getAccess().getReasons());
		}
		return new LocationOption(location, Reach.UNCERTAIN, best, allRoutes, ImmutableList.copyOf(missing));
	}

	private static Optional<RouteOption> first(List<RouteOption> sortedRoutes, RequirementStatus status)
	{
		return sortedRoutes.stream().filter(r -> r.getAccess().getStatus() == status).findFirst();
	}

	/** Cannon allowed there and none of its monsters is known to be immune to it. */
	private boolean cannonSuits(Location location)
	{
		return location.getCannon() == TriState.YES && location.getMonsterKeys().stream()
			.map(data::monster).noneMatch(m -> m.isPresent() && m.get().getCannonImmune() == TriState.YES);
	}

	private static LocationOption unreachable(Location location, ImmutableList<RouteOption> routes,
		List<String> missing)
	{
		return new LocationOption(location, Reach.UNREACHABLE, Optional.empty(), routes,
			ImmutableList.copyOf(missing));
	}

	private Comparator<LocationOption> ranking(LocationOptions options)
	{
		Comparator<LocationOption> order = Comparator.comparing(o -> o.getReach() != Reach.REACHABLE);
		if (options.isCannon())
		{
			order = order.thenComparing(o -> !cannonSuits(o.getLocation()));
		}
		if (options.isBursting())
		{
			order = order.thenComparing(o -> o.getLocation().getGoodForBursting() != TriState.YES);
		}
		return order
			.thenComparing(o -> o.getBestRoute().map(RouteOption::isWalk).orElse(false))
			.thenComparing(o -> !o.getBestRoute().map(RouteOption::isTimed).orElse(false))
			.thenComparingDouble(o -> o.getBestRoute().map(RouteOption::totalSeconds).orElse(0.0))
			.thenComparing(o -> -o.getLocation().getSpawnCount().orElse(0))
			.thenComparing(o -> o.getLocation().getId());
	}
}
