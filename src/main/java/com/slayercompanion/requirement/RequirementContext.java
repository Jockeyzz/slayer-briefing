package com.slayercompanion.requirement;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.RuneSupplyData;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import lombok.NonNull;
import lombok.Value;

/**
 * Everything a requirement can be checked against: the player, what they own, what they told the config, and
 * which items stand in for runes.
 */
@Value
public class RequirementContext
{
	@NonNull
	PlayerProfile profile;
	@NonNull
	OwnedItems owned;
	/** Assumptions the player switched on in the config; every other assumption counts as not met. */
	@NonNull
	ImmutableSet<Assumption> assumptions;
	@NonNull
	RuneSupplyData runeSupply;

	/** For checks without config or rune data (equipment requirements): assumptions off, no rune substitutes. */
	public static RequirementContext of(PlayerProfile profile, OwnedItems owned)
	{
		return new RequirementContext(profile, owned, ImmutableSet.of(), RuneSupplyData.EMPTY);
	}
}
