package com.slayercompanion.data.requirement;

import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import lombok.Value;

/**
 * A quest (or miniquest) in a given state, normally finished.
 */
@Value
public class QuestRequirement implements Requirement
{
	/** Wiki page name of the quest, as stored in the data. */
	String questName;
	/** The RuneLite quest, resolved by {@link Quest#getName()} first, then by constant name; empty if neither matches. */
	Optional<Quest> quest;
	QuestState state;

	@Override
	public RequirementType getType()
	{
		return RequirementType.QUEST;
	}
}
