package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.requirement.Requirement;
import java.util.Optional;
import lombok.Value;

/**
 * A teleport or transport from {@code travel.json} (curated, wiki-sourced).
 */
@Value
public class TravelMethod
{
	public enum Kind
	{
		SPELL,
		ITEM,
		TRANSPORT,
		/** "Walk from &lt;town&gt;": no teleport; {@link #arrival} is the town, where the estimate starts. */
		WALK,
	}

	String id;
	String name;
	Kind kind;
	String destination;
	/** Where the method puts the player, from a wiki map; empty when no page gives it. */
	Optional<Tile> arrival;
	/** Estimated time of the teleport(s) themselves (see the data's estimate rule). */
	double castSeconds;
	ImmutableList<Requirement> requirements;
	String source;

	@Value
	public static class Tile
	{
		int x;
		int y;
		int plane;
	}
}
