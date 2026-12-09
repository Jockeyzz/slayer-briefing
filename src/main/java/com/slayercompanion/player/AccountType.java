package com.slayercompanion.player;

/**
 * Account type, from varbit {@code IRONMAN} (values documented in {@code docs/research/player-state.md}).
 */
public enum AccountType
{
	NORMAL,
	IRONMAN,
	ULTIMATE_IRONMAN,
	HARDCORE_IRONMAN,
	GROUP_IRONMAN,
	HARDCORE_GROUP_IRONMAN,
	UNRANKED_GROUP_IRONMAN;

	/** Any self-sufficient account type, which defaults the plugin's ironman mode on. */
	public boolean isIronman()
	{
		return this != NORMAL;
	}
}
