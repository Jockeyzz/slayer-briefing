package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import java.util.Optional;
import lombok.Value;

/** One line of the "what to bring" list. */
@Value
public class InventoryItem
{
	public enum Category
	{
		/** Protection, finishing or access item the task needs. */
		MANDATORY,
		/** Item or runes for the chosen route's travel method. */
		TELEPORT,
		/** Antipoison or anti-venom. */
		POISON_CURE,
		/** Ammunition of the recommended loadout. */
		AMMO,
		/** Runes for the recommended loadout's spell. */
		RUNES,
		/** Dwarf multicannon and cannonballs (never in ironman mode). */
		CANNON,
		/** Runes for bursting or barraging (never in ironman mode). */
		BURST,
		/** Optional helpful items: recommended extras, antifire, prayer-restoring potions. */
		EXTRA,
		/** A generic reminder (food); ownership is not checked. */
		GENERIC,
	}

	public enum Ownership
	{
		OWNED,
		MISSING,
		NOT_CHECKED,
	}

	Category category;
	String label;
	String reason;
	/** Ids that count, owned first; empty for generic lines. */
	ImmutableList<Integer> itemIds;
	/** The owned id to show (icon), when one is owned. */
	Optional<Integer> ownedItemId;
	/** Free-text amount, e.g. "1 per kill" or "3 per cast"; empty when one is enough. */
	Optional<String> quantity;
	Ownership ownership;
	boolean mandatory;
}
