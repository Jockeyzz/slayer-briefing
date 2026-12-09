package com.slayercompanion.requirement;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.Spell.RuneCost;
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
import com.slayercompanion.data.requirement.VarbitRequirement;
import com.slayercompanion.player.Diary;
import com.slayercompanion.player.PlayerProfile;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.QuestState;

/**
 * The one evaluator for data requirements (equipment, spells, locations, travel). Pure.
 */
public final class RequirementEvaluator
{
	private RequirementEvaluator()
	{
	}

	/** All of {@code requirements}: unmet if any is unmet (with every unmet reason), else unknown if any is. */
	public static RequirementResult all(List<Requirement> requirements, RequirementContext ctx)
	{
		List<String> unmet = new ArrayList<>();
		List<String> unknown = new ArrayList<>();
		for (Requirement r : requirements)
		{
			RequirementResult result = evaluate(r, ctx);
			if (result.getStatus() == RequirementStatus.UNMET)
			{
				unmet.addAll(result.getReasons());
			}
			else if (result.getStatus() == RequirementStatus.UNKNOWN)
			{
				unknown.addAll(result.getReasons());
			}
		}
		if (!unmet.isEmpty())
		{
			return new RequirementResult(RequirementStatus.UNMET, ImmutableList.copyOf(unmet));
		}
		if (!unknown.isEmpty())
		{
			return new RequirementResult(RequirementStatus.UNKNOWN, ImmutableList.copyOf(unknown));
		}
		return RequirementResult.MET;
	}

	public static RequirementResult evaluate(Requirement r, RequirementContext ctx)
	{
		PlayerProfile profile = ctx.getProfile();
		switch (r.getType())
		{
			case SKILL:
			{
				// Equipment level requirements cannot be met with a boost. Other requirements are also checked against
				// real levels, because the plugin does not know what boosts the player will bring.
				SkillRequirement s = (SkillRequirement) r;
				int have = profile.level(s.getSkill());
				return check(have >= s.getLevel(), "Needs " + s.getLevel() + " " + s.getSkill().getName()
					+ " (have " + have + ")");
			}
			case QUEST:
			{
				QuestRequirement q = (QuestRequirement) r;
				if (!q.getQuest().isPresent())
				{
					return RequirementResult.unknown("Quest not recognised: " + q.getQuestName());
				}
				boolean started = q.getState() == QuestState.IN_PROGRESS;
				return check(reaches(profile.questState(q.getQuest().get()), q.getState()),
					"Needs quest " + q.getQuestName() + (started ? " started" : ""));
			}
			case COMBAT:
			{
				int level = ((CombatLevelRequirement) r).getLevel();
				return check(profile.getCombatLevel() >= level, "Needs combat level " + level);
			}
			case DIARY:
			{
				DiaryRequirement d = (DiaryRequirement) r;
				return check(profile.hasDiary(new Diary(d.getRegion(), d.getTier())),
					"Needs the " + words(d.getRegion().name()) + " " + words(d.getTier().name()) + " diary");
			}
			case MEMBERS:
				return check(profile.isMembers(), "Needs a members world");
			case SLAYER_UNLOCK:
			{
				SlayerUnlockRequirement u = (SlayerUnlockRequirement) r;
				return check(profile.hasSlayerUnlock(u.getUnlockRow()), "Needs Slayer reward " + u.getName());
			}
			case SPELLBOOK:
			{
				SpellbookRequirement s = (SpellbookRequirement) r;
				if (!profile.getSpellbook().isPresent())
				{
					return RequirementResult.unknown("Spellbook not known (needs " + words(s.getBook().name()) + ")");
				}
				return check(profile.getSpellbook().get() == s.getBook(),
					"Needs the " + words(s.getBook().name()) + " spellbook");
			}
			case UNLOCK:
			{
				VarbitRequirement v = (VarbitRequirement) r;
				Optional<Integer> value = profile.varbit(v.getVarbit());
				if (!value.isPresent())
				{
					return RequirementResult.unknown("Not read: " + v.getVarbit());
				}
				return check(value.get() == v.getValue(), "Needs " + v.getVarbit() + " = " + v.getValue());
			}
			case ITEM:
			{
				ItemRequirement i = (ItemRequirement) r;
				long have = 0;
				for (int id : i.getItemIds())
				{
					// The exact items listed: a charged glory and an uncharged one share stats, not teleports.
					have += ctx.getOwned().heldQuantity(id);
				}
				String what = i.getName().orElse("item " + i.getItemIds().get(0));
				return check(have >= i.getQuantity(), "Needs " + (i.getQuantity() > 1 ? i.getQuantity() + " x " : "")
					+ what);
			}
			case RUNES:
				return runes((RunesRequirement) r, ctx);
			case ASSUMPTION:
			{
				AssumptionRequirement a = (AssumptionRequirement) r;
				return check(ctx.getAssumptions().contains(a.getAssumption()),
					"Not enabled in config: " + words(a.getAssumption().name()));
			}
			case ANY_OF:
				return anyOf((AnyOfRequirement) r, ctx);
			case UNKNOWN:
				return RequirementResult.unknown(((UnknownRequirement) r).getNote());
			default:
				return RequirementResult.unknown("Unsupported requirement " + r.getType());
		}
	}

	private static RequirementResult anyOf(AnyOfRequirement r, RequirementContext ctx)
	{
		List<String> unmet = new ArrayList<>();
		List<String> unknown = new ArrayList<>();
		for (Requirement inner : r.getOf())
		{
			RequirementResult s = evaluate(inner, ctx);
			if (s.isMet())
			{
				return RequirementResult.MET;
			}
			(s.getStatus() == RequirementStatus.UNKNOWN ? unknown : unmet).addAll(s.getReasons());
		}
		if (!unknown.isEmpty())
		{
			return RequirementResult.unknown("One of: " + String.join("; ", unknown));
		}
		return RequirementResult.unmet("One of: " + String.join("; ", unmet));
	}

	/**
	 * One cast: each rune is provided by an owned rune-providing item (any storage, assuming the player wields it),
	 * or owned in the quantity needed, counting combination runes and the rune pouch.
	 */
	private static RequirementResult runes(RunesRequirement r, RequirementContext ctx)
	{
		Set<Integer> provided = new HashSet<>();
		for (int itemId : ctx.getOwned().itemIds())
		{
			provided.addAll(ctx.getRuneSupply().providedBy(itemId));
		}
		List<String> missing = new ArrayList<>();
		for (RuneCost cost : r.getRunes())
		{
			if (provided.contains(cost.getItemId()))
			{
				continue;
			}
			long have = ctx.getOwned().quantity(cost.getItemId());
			for (Map.Entry<Integer, ImmutableSet<Integer>> combo : ctx.getRuneSupply().getCombinationRunes().entrySet())
			{
				if (combo.getValue().contains(cost.getItemId()))
				{
					have += ctx.getOwned().quantity(combo.getKey());
				}
			}
			if (have < cost.getQuantity())
			{
				missing.add(cost.getQuantity() + " " + cost.getName());
			}
		}
		return check(missing.isEmpty(), "Needs runes: " + String.join(", ", missing));
	}

	/** A quest requirement in progress is met by a finished quest too. */
	private static boolean reaches(QuestState have, QuestState wanted)
	{
		if (wanted == QuestState.NOT_STARTED)
		{
			return true;
		}
		if (wanted == QuestState.IN_PROGRESS)
		{
			return have != QuestState.NOT_STARTED;
		}
		return have == QuestState.FINISHED;
	}

	private static RequirementResult check(boolean met, String reasonIfNot)
	{
		return met ? RequirementResult.MET : RequirementResult.unmet(reasonIfNot);
	}

	/** {@code WESTERN_PROVINCES} -> {@code Western provinces}. */
	static String words(String constant)
	{
		String lower = constant.toLowerCase(Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
	}
}
