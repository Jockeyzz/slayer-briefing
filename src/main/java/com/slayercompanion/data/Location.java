package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.requirement.Requirement;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.Value;

/**
 * A place to kill a task's monsters, from {@code locations.json} (curated routes and flags joined with the wiki
 * task page's locations table).
 */
@Value
public class Location
{
	/** {@code <task file>/<location>}, e.g. {@code abyssal-demons/catacombs-of-kourend}. */
	String id;
	/** The task, or boss sub-task, whose monsters are killed here. */
	TaskKey task;
	String name;
	/** The Konar area (SlayerArea id) this location is in, when curated. */
	OptionalInt konarAreaId;
	ImmutableList<String> monsterKeys;
	/** Monsters of the task spawning here, from the wiki table; empty when unknown. */
	OptionalInt spawnCount;
	TriState multiCombat;
	TriState cannon;
	TriState safespot;
	TriState goodForBursting;
	boolean wilderness;
	boolean taskOnly;
	ImmutableList<Requirement> requirements;
	ImmutableList<Route> travel;
	String source;
	Optional<String> routesSource;
	/**
	 * Where to send a path to (the Shortest Path integration): the wiki map pins of the monsters, else the mapped
	 * entrances the routes lead to; empty when neither is on a wiki map. Never estimated.
	 */
	ImmutableList<MapPoint> points;
	PointsFrom pointsFrom;
	/** Where {@link #points} come from (wiki page URL, or several separated by spaces); empty with no points. */
	Optional<String> pointsSource;

	public enum PointsFrom
	{
		/** Monster spawn pins from the task page's map (or the curated table's pins). */
		MONSTERS,
		/** No pins: the mapped dungeon entrances of the routes instead. */
		ENTRANCE,
		NONE,
	}

	/** A game tile as the wiki maps give it: plain world coordinates, so the domain needs no RuneLite types. */
	@Value
	public static class MapPoint
	{
		int x;
		int y;
		int plane;
	}

	/** One way to get here: a travel method, then a walk whose estimate may cover only part of the way. */
	@Value
	public static class Route
	{
		String methodId;
		/** Estimated seconds for the legs with wiki coordinates, transitions included. */
		double walkSeconds;
		int walkTiles;
		int transitions;
		/** False when a leg (usually a dungeon interior) has no wiki coordinates: walkSeconds is a lower bound. */
		boolean walkComplete;
		/**
		 * True when every leg outside a dungeon interior has wiki coordinates. Only such routes are compared by
		 * time; the others would look faster than they are.
		 */
		boolean surfaceComplete;
	}
}
