package com.slayercompanion.data;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import java.util.HashSet;
import java.util.Set;
import lombok.Value;

/**
 * What can stand in for a spell's runes, from {@code runes.json}: combination runes (wiki Combination runes: they
 * "count as one of each type of the runes required to make them") and worn items that provide unlimited runes
 * (Elemental staves, Kodai wand, charged tomes).
 */
@Value
public class RuneSupplyData
{
	public static final RuneSupplyData EMPTY = new RuneSupplyData(ImmutableMap.of(), ImmutableMap.of());

	/** Combination rune id -> the rune ids it counts as. */
	ImmutableMap<Integer, ImmutableSet<Integer>> combinationRunes;
	/** Worn item id -> rune ids it provides without limit, combination runes already expanded. */
	ImmutableMap<Integer, ImmutableSet<Integer>> itemSources;

	/** The runes a worn item provides without limit; empty for most items. */
	public ImmutableSet<Integer> providedBy(int itemId)
	{
		return itemSources.getOrDefault(itemId, ImmutableSet.of());
	}

	/** Expands combination runes into the runes they count as (a staff of lava provides earth and fire). */
	static ImmutableSet<Integer> expand(Set<Integer> runes, ImmutableMap<Integer, ImmutableSet<Integer>> combos)
	{
		Set<Integer> out = new HashSet<>(runes);
		for (int rune : runes)
		{
			out.addAll(combos.getOrDefault(rune, ImmutableSet.of()));
		}
		return ImmutableSet.copyOf(out);
	}
}
