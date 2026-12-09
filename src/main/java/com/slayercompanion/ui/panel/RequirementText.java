package com.slayercompanion.ui.panel;

import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.AssumptionRequirement;
import com.slayercompanion.data.requirement.CombatLevelRequirement;
import com.slayercompanion.data.requirement.DiaryRequirement;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.QuestRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.RunesRequirement;
import com.slayercompanion.data.requirement.SkillRequirement;
import com.slayercompanion.data.requirement.SlayerUnlockRequirement;
import com.slayercompanion.data.requirement.SpellbookRequirement;
import com.slayercompanion.data.requirement.UnknownRequirement;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.runelite.api.QuestState;

/** Short player-facing wording of a requirement, for "Needs ..." lines; wording follows RequirementEvaluator. */
final class RequirementText
{
	private RequirementText()
	{
	}

	static String all(List<Requirement> requirements)
	{
		return requirements.stream().map(RequirementText::describe).collect(Collectors.joining(", "));
	}

	static String describe(Requirement r)
	{
		switch (r.getType())
		{
			case SKILL:
			{
				SkillRequirement s = (SkillRequirement) r;
				return s.getLevel() + " " + s.getSkill().getName();
			}
			case QUEST:
			{
				QuestRequirement q = (QuestRequirement) r;
				return q.getQuestName() + (q.getState() == QuestState.IN_PROGRESS ? " (started)" : "");
			}
			case COMBAT:
				return "combat level " + ((CombatLevelRequirement) r).getLevel();
			case DIARY:
			{
				DiaryRequirement d = (DiaryRequirement) r;
				return words(d.getRegion().name()) + " " + words(d.getTier().name()).toLowerCase(Locale.ROOT)
					+ " diary";
			}
			case MEMBERS:
				return "members";
			case SLAYER_UNLOCK:
				return "Slayer reward " + ((SlayerUnlockRequirement) r).getName();
			case SPELLBOOK:
				return words(((SpellbookRequirement) r).getBook().name()) + " spellbook";
			case UNLOCK:
				return "an unlock";
			case ITEM:
			{
				ItemRequirement i = (ItemRequirement) r;
				String what = i.getName().orElse("an item");
				return i.getQuantity() > 1 ? i.getQuantity() + " x " + what : what;
			}
			case RUNES:
				return ((RunesRequirement) r).getRunes().stream().map(c -> c.getQuantity() + " " + c.getName())
					.collect(Collectors.joining(", "));
			case ASSUMPTION:
				return words(((AssumptionRequirement) r).getAssumption().name()) + " (config)";
			case ANY_OF:
				return ((AnyOfRequirement) r).getOf().stream().map(RequirementText::describe)
					.collect(Collectors.joining(" or ", "(", ")"));
			case UNKNOWN:
				return ((UnknownRequirement) r).getNote();
			default:
				return "unknown";
		}
	}

	/** "KOUREND_AND_KEBOS" -> "Kourend and kebos". */
	static String words(String enumName)
	{
		String s = enumName.toLowerCase(Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}
}
