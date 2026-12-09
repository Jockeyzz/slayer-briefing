package com.slayercompanion.data.requirement;

import net.runelite.api.Skill;
import lombok.Value;

/**
 * A level in one skill.
 */
@Value
public class SkillRequirement implements Requirement
{
	Skill skill;
	int level;
	/** False when the wiki says the base level is needed (as for equipment). */
	boolean boostable;

	@Override
	public RequirementType getType()
	{
		return RequirementType.SKILL;
	}
}
