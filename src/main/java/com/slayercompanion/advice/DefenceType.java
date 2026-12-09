package com.slayercompanion.advice;

/** The seven defence stats a player's attack is checked against. */
public enum DefenceType
{
	STAB("Stab"),
	SLASH("Slash"),
	CRUSH("Crush"),
	MAGIC("Magic"),
	RANGED_LIGHT("Ranged (light)"),
	RANGED_STANDARD("Ranged (standard)"),
	RANGED_HEAVY("Ranged (heavy)");

	private final String displayName;

	DefenceType(String displayName)
	{
		this.displayName = displayName;
	}

	public String getDisplayName()
	{
		return displayName;
	}
}
