package com.slayercompanion.gear;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.CombatStyle;
import java.util.Optional;
import lombok.Value;

/**
 * Outcome of one optimisation: the best loadout per combat style (absent when the player has nothing that can damage
 * the monster with that style), the overall best, and what was left out.
 */
@Value
public class GearResult
{
	ImmutableMap<CombatStyle, StyleLoadout> byStyle;
	Optional<StyleLoadout> best;
	/** Owned items not considered, with the reason. */
	ImmutableList<ExcludedItem> excluded;
	/** Required-item constraints none of whose items the player owns (and can wear); ignored in the search. */
	ImmutableList<RequiredItems> unmetRequirements;
	/** Other remarks for the UI, e.g. "spellbook unknown: spells from every spellbook were considered". */
	ImmutableList<String> notes;

	public Optional<StyleLoadout> forStyle(CombatStyle style)
	{
		return Optional.ofNullable(byStyle.get(style));
	}
}
