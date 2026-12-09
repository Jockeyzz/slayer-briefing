package com.slayercompanion.advice;

import lombok.Value;

/** Something the player should know before trusting the advice. */
@Value
public class AdviceWarning
{
	public enum Kind
	{
		/** The game reported a task our data does not have; no advice is built. */
		UNKNOWN_TASK,
		/** The bank was never opened with the plugin running, so gear and items come from inventory and worn only. */
		BANK_NEVER_SCANNED,
		/** A required protection, finishing or access item is not owned. */
		MANDATORY_ITEM_MISSING,
		/** No owned weapon, ammunition or spell can damage the monster. */
		NO_LOADOUT,
		/** No location data, or none the player can reach. */
		NO_LOCATION,
		/** The location shown can be entered, but none of its curated routes is available to the player. */
		NO_ROUTE,
		/** The location shown could not be fully checked (an unreadable requirement). */
		LOCATION_UNCERTAIN,
		/** Owned items were left out of the gear search because their requirements are unknown. */
		ITEMS_SKIPPED,
		/** The task has no monster data to advise on (the generic boss task). */
		NO_MONSTER,
	}

	Kind kind;
	String text;
}
