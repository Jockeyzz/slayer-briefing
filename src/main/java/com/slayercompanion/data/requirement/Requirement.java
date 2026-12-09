package com.slayercompanion.data.requirement;

/**
 * Something a player must have or have done: the shared {@code Requirement} type of {@code data-schema.md}.
 * Evaluation against a player profile lives outside the data package.
 */
public interface Requirement
{
	RequirementType getType();
}
