package com.slayercompanion.requirement;

/**
 * Whether a player meets a requirement. UNKNOWN when the data cannot state it precisely or the player state
 * needed was not read; never guessed.
 */
public enum RequirementStatus
{
	MET,
	UNMET,
	UNKNOWN,
}
