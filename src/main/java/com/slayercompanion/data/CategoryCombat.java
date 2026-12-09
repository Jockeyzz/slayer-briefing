package com.slayercompanion.data;

/**
 * Which combat class a weapon category belongs to (wiki Module:CombatStyles).
 */
public enum CategoryCombat
{
	MELEE,
	RANGED,
	MAGIC,
	/** Categories whose styles span more than one class (e.g. salamanders). */
	MULTIPLE,
	NONE,
}
