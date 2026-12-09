package com.slayercompanion.gear;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.items.ItemStorage;
import java.util.EnumSet;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * Player preferences for the optimiser (from the config, see {@code AdviceOptionsFactory}). The quantity thresholds are plugin heuristics, not
 * game facts: they only stop the optimiser from building a loadout around a handful of arrows or runes.
 */
@Value
@Builder(toBuilder = true)
public class GearOptions
{
	public static final GearOptions DEFAULTS = GearOptions.builder().build();

	/** Item ids the player never wants suggested (config). */
	@NonNull
	@Builder.Default
	ImmutableSet<Integer> excludedItemIds = ImmutableSet.of();
	/** Storages whose items count as owned. */
	@NonNull
	@Builder.Default
	ImmutableSet<ItemStorage> storages = ImmutableSet.copyOf(EnumSet.allOf(ItemStorage.class));
	/** False for ironman mode or "no bursting": burst and barrage (multi-target spells) are never picked. */
	@Builder.Default
	boolean allowMultiTargetSpells = true;
	/** Fewest arrows, bolts, javelins or stackable thrown weapons a ranged loadout may rely on. */
	@Builder.Default
	int minAmmo = 100;
	/** Fewest casts the owned runes must cover for a spell to be picked. */
	@Builder.Default
	int minCasts = 100;
	/**
	 * Offer items whose wear requirements are unknown (sources conflict, or a requirement the client cannot read)
	 * instead of excluding them. The player chose to risk a suggestion they cannot wear.
	 */
	@Builder.Default
	boolean includeUnconfirmedRequirements = false;
}
