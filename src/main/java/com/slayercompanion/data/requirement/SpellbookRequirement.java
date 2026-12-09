package com.slayercompanion.data.requirement;

import com.slayercompanion.data.Spellbook;
import lombok.Value;

/**
 * Being on a given spellbook.
 */
@Value
public class SpellbookRequirement implements Requirement
{
	Spellbook book;

	@Override
	public RequirementType getType()
	{
		return RequirementType.SPELLBOOK;
	}
}
