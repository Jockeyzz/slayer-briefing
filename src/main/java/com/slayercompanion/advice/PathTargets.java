package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.RequirementType;
import com.slayercompanion.location.LocationOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where a Shortest Path path for the task may end: pins of every location the panel offers to go to, so the player
 * can path to the chosen one or to any other place listed. Pure.
 *
 * <p>Those are the chosen location (which may be the fallback the player can only walk to: own requirements met, no
 * usable route), then the other REACHABLE or UNCERTAIN ones in the advice's order. Konar's area, Krystilia's
 * Wilderness rule and the Wilderness option are already applied by the location advisor, so they hold here too.
 * One path goes to one location's targets ({@link TaskAdvice#pathTargets(String)}); with several, Shortest Path
 * finds whichever is cheapest to reach.
 */
public final class PathTargets
{
	/**
	 * Pins kept per location. Spawn maps can carry over a hundred pins; a central one plus a few spread out are
	 * enough for a path to "the nearest spot" (plugin heuristic, not a game fact).
	 */
	static final int PER_LOCATION = 5;
	/** Distance between tiles on different planes: never "close". */
	private static final int OTHER_PLANE = 100_000;

	private PathTargets()
	{
	}

	public static ImmutableList<PathTarget> from(Optional<LocationChoice> choice, List<TaskItemStatus> taskItems)
	{
		if (!choice.isPresent())
		{
			return ImmutableList.of();
		}
		List<ImmutableMap<Integer, Integer>> taskGroups = taskItemGroups(taskItems);
		ImmutableList.Builder<PathTarget> out = ImmutableList.builder();
		for (Location location : offered(choice.get()))
		{
			List<ImmutableMap<Integer, Integer>> groups = new ArrayList<>(taskGroups);
			groups.addAll(locationItemGroups(location.getRequirements()));
			ImmutableList<ImmutableMap<Integer, Integer>> requirements = ImmutableList.copyOf(groups);
			// spread() keeps distinct pins, and one path goes to one location, so no point is sent twice.
			for (Location.MapPoint p : spread(location.getPoints(), PER_LOCATION))
			{
				out.add(new PathTarget(p.getX(), p.getY(), p.getPlane(), location.getId(), requirements));
			}
		}
		return out.build();
	}

	/** The chosen location, then the other places the panel lists as reachable or uncertain. */
	static List<Location> offered(LocationChoice choice)
	{
		List<Location> out = new ArrayList<>();
		choice.getChosen().ifPresent(o -> out.add(o.getLocation()));
		for (LocationOption o : choice.alternatives())
		{
			out.add(o.getLocation());
		}
		return out;
	}

	/**
	 * Up to {@code max} points: the one closest to all others first, then each time the one farthest from those
	 * already kept. Deterministic (ties keep data order).
	 */
	static List<Location.MapPoint> spread(List<Location.MapPoint> points, int max)
	{
		List<Location.MapPoint> kept = new ArrayList<>();
		if (points.isEmpty())
		{
			return kept;
		}
		Location.MapPoint centre = points.get(0);
		long best = Long.MAX_VALUE;
		for (Location.MapPoint p : points)
		{
			long sum = 0;
			for (Location.MapPoint q : points)
			{
				sum += distance(p, q);
			}
			if (sum < best)
			{
				best = sum;
				centre = p;
			}
		}
		kept.add(centre);
		while (kept.size() < max)
		{
			Location.MapPoint farthest = null;
			int far = 0;
			for (Location.MapPoint p : points)
			{
				int nearest = Integer.MAX_VALUE;
				for (Location.MapPoint k : kept)
				{
					nearest = Math.min(nearest, distance(p, k));
				}
				if (nearest > far)
				{
					far = nearest;
					farthest = p;
				}
			}
			if (farthest == null)
			{
				break;
			}
			kept.add(farthest);
		}
		return kept;
	}

	private static int distance(Location.MapPoint a, Location.MapPoint b)
	{
		if (a.getPlane() != b.getPlane())
		{
			return OTHER_PLANE;
		}
		return Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getY() - b.getY()));
	}

	/**
	 * Task items to bring that the player owns and carries (not worn: worn gear is the gear advice's business), so
	 * Shortest Path can fetch them from the bank on the way. Missing items are left out: the panel already says so,
	 * and Shortest Path would only report them as not found.
	 */
	static List<ImmutableMap<Integer, Integer>> taskItemGroups(List<TaskItemStatus> taskItems)
	{
		List<ImmutableMap<Integer, Integer>> out = new ArrayList<>();
		for (TaskItemStatus s : taskItems)
		{
			TaskItem item = s.getItem();
			if (s.getStatus() == TaskItemStatus.Status.CARRIED && item.isMandatory()
				&& item.getRole() != TaskItem.Role.WEAPON && !item.getCarriedItemIds().isEmpty())
			{
				out.add(group(item.getCarriedItemIds(), 1));
			}
		}
		return out;
	}

	/**
	 * The location's item requirements (light source, rope, spade). An "any of" counts when its alternatives are
	 * items, or items plus alternatives we cannot check (those cannot be expressed as items, and the location
	 * advice already called them unknown); one with a skill, quest or other alternative is left out, as Shortest
	 * Path would wrongly report it missing.
	 */
	static List<ImmutableMap<Integer, Integer>> locationItemGroups(List<Requirement> requirements)
	{
		List<ImmutableMap<Integer, Integer>> out = new ArrayList<>();
		for (Requirement r : requirements)
		{
			if (r instanceof ItemRequirement)
			{
				ItemRequirement item = (ItemRequirement) r;
				out.add(group(item.getItemIds(), item.getQuantity()));
			}
			else if (r instanceof AnyOfRequirement)
			{
				Map<Integer, Integer> any = new LinkedHashMap<>();
				boolean expressible = true;
				for (Requirement alt : ((AnyOfRequirement) r).getOf())
				{
					if (alt instanceof ItemRequirement)
					{
						ItemRequirement item = (ItemRequirement) alt;
						item.getItemIds().forEach(id -> any.merge(id, Math.max(1, item.getQuantity()), Math::min));
					}
					else if (alt.getType() != RequirementType.UNKNOWN)
					{
						expressible = false;
					}
				}
				if (expressible && !any.isEmpty())
				{
					out.add(ImmutableMap.copyOf(any));
				}
			}
		}
		return out;
	}

	private static ImmutableMap<Integer, Integer> group(List<Integer> ids, int quantity)
	{
		Map<Integer, Integer> map = new LinkedHashMap<>();
		ids.forEach(id -> map.putIfAbsent(id, Math.max(1, quantity)));
		return ImmutableMap.copyOf(map);
	}
}
