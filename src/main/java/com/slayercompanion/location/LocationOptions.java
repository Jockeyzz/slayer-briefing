package com.slayercompanion.location;

import lombok.Value;
import lombok.With;

/**
 * Player choices that change which locations are suggested and how they rank (from the config).
 */
@Value
@With
public class LocationOptions
{
	public static final LocationOptions DEFAULT = new LocationOptions(false, false, false);

	/** Suggest Wilderness locations for tasks that do not require the Wilderness. */
	boolean allowWilderness;
	/**
	 * The player can and wants to use a dwarf multicannon (owns every part, quest done, allowed by config): cannon
	 * locations rank first.
	 */
	boolean cannon;
	/** The player can and wants to burst/barrage (a castable multi-target spell): locations good for it rank first. */
	boolean bursting;
}
