package com.slayercompanion.data;

/**
 * How a monster attacks, normalised from the wiki's attack style field (data-schema.md, AttackStyle).
 */
public enum AttackStyle
{
	STAB,
	SLASH,
	CRUSH,
	/** Melee with the type not stated by the wiki. */
	MELEE,
	RANGED,
	MAGIC,
	DRAGONFIRE,
	TYPELESS,
	OTHER,
}
