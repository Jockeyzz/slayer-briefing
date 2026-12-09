package com.slayercompanion.gear;

import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.data.Monster;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * Everything one optimisation needs; immutable so it can be handed to an executor.
 */
@Value
@Builder(toBuilder = true)
public class GearRequest
{
	@NonNull
	OwnedItems owned;
	@NonNull
	PlayerProfile profile;
	@NonNull
	Monster monster;
	/** Whether the monster counts for the player's slayer task (overrides {@link CombatAssumptions#isOnSlayerTask}). */
	@Builder.Default
	boolean onTask = true;
	@NonNull
	@Builder.Default
	CombatAssumptions assumptions = CombatAssumptions.NONE;
	@NonNull
	@Builder.Default
	GearConstraints constraints = GearConstraints.NONE;
	@NonNull
	@Builder.Default
	GearOptions options = GearOptions.DEFAULTS;
}
