package com.slayercompanion.gear;

import lombok.Value;

/**
 * An owned item the optimiser did not consider, and why, so the UI can mention it.
 */
@Value
public class ExcludedItem
{
	public enum Reason
	{
		/** The sources conflict or state the requirement imprecisely; see the item's requirement candidates. */
		UNKNOWN_REQUIREMENTS,
		/** A requirement is not met (level, quest, diary, ...). */
		REQUIREMENTS_NOT_MET,
		/** Its data version (uncharged, empty, broken, inactive, degraded to 0) suggests it needs charging or repair. */
		NEEDS_CHARGES_OR_REPAIR,
		/** A bow or crossbow whose ammunition the data does not know. */
		AMMO_UNKNOWN,
		/** A bow or crossbow with no compatible ammunition owned in the minimum quantity. */
		NO_AMMO,
		/** Ammunition or a thrown weapon owned in less than the minimum quantity. */
		TOO_FEW,
		/** Excluded in the plugin settings. */
		EXCLUDED_BY_CONFIG,
		/** Forbidden by the task constraints. */
		FORBIDDEN,
	}

	int itemId;
	String name;
	Reason reason;
	String detail;
}
