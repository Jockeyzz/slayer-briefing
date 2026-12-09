package com.slayercompanion.items;

/**
 * Where an owned item was seen. Which storages count as "owned" is a config choice ("Use banked items").
 */
public enum ItemStorage
{
	INVENTORY,
	WORN,
	/** Last bank snapshot; may be from an earlier session. */
	BANK,
	/** Runes in the rune pouch, read from varbits. */
	RUNE_POUCH,
}
