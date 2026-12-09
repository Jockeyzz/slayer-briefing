package com.slayercompanion.data;

/**
 * The attack type of a player's weapon style (wiki Module:CombatStyles).
 */
public enum AttackType
{
	STAB,
	SLASH,
	CRUSH,
	RANGED,
	MAGIC,
	/** Styles that do not attack (e.g. salamander or chinchompa entries without a type). */
	NONE,
}
