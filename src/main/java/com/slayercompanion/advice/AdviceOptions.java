package com.slayercompanion.advice;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.gear.GearOptions;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * Player choices that shape the advice (from the config, see {@code AdviceOptionsFactory}). Ironman mode is already resolved
 * ({@link IronmanMode#resolve}); it overrides the cannon and bursting choices: an ironman is never told to use a
 * cannon or to burst or barrage.
 */
@Value
@Builder(toBuilder = true)
public class AdviceOptions
{
	public static final AdviceOptions DEFAULTS = AdviceOptions.builder().build();

	boolean ironman;
	/** The player wants cannon locations and supplies when they own a cannon. */
	boolean cannon;
	/** The player wants burst/barrage locations and runes when they can cast them. */
	boolean bursting;
	boolean allowWilderness;
	@NonNull
	@Builder.Default
	ImmutableSet<Assumption> assumptions = ImmutableSet.of();
	/** Assumed boosts and prayers: calculation inputs for DPS, never advice. */
	@NonNull
	@Builder.Default
	CombatAssumptions combat = CombatAssumptions.NONE;
	@NonNull
	@Builder.Default
	GearOptions gear = GearOptions.DEFAULTS;

	public boolean isCannonAllowed()
	{
		return cannon && !ironman;
	}

	public boolean isBurstingAllowed()
	{
		return bursting && !ironman;
	}
}
