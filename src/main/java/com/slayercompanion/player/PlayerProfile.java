package com.slayercompanion.player;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.Spellbook;
import java.util.Optional;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

/**
 * What the pure core needs to know about the player besides items: levels, quests, diaries, spellbook,
 * account type and slayer rewards. Immutable snapshot; read on the client thread by {@link PlayerProfileReader}.
 */
@Value
@Builder(toBuilder = true)
public class PlayerProfile
{
	/** Real (unboosted) levels. Skills not present are treated as level 1 (Hitpoints 10). */
	@Singular
	ImmutableMap<Skill, Integer> levels;
	int combatLevel;
	/** Quests not present are {@link QuestState#NOT_STARTED}. */
	@Singular
	ImmutableMap<Quest, QuestState> quests;
	@Singular
	ImmutableSet<Diary> diaries;
	/** Empty when the spellbook varbit value is not mapped (see player-state.md). */
	@NonNull
	@Builder.Default
	Optional<Spellbook> spellbook = Optional.empty();
	@NonNull
	@Builder.Default
	AccountType accountType = AccountType.NORMAL;
	boolean members;
	/** Purchased slayer rewards, as SlayerUnlock DB row ids. */
	@Singular
	ImmutableSet<Integer> slayerUnlockRows;
	/** Values of named gameval varbits that data requirements refer to (e.g. slayer auto-kill toggles). */
	@Singular
	ImmutableMap<String, Integer> varbits;

	public int level(Skill skill)
	{
		Integer level = levels.get(skill);
		if (level != null)
		{
			return level;
		}
		return skill == Skill.HITPOINTS ? 10 : 1;
	}

	public QuestState questState(Quest quest)
	{
		return quests.getOrDefault(quest, QuestState.NOT_STARTED);
	}

	public boolean hasDiary(Diary diary)
	{
		return diaries.contains(diary);
	}

	public boolean hasSlayerUnlock(int unlockRow)
	{
		return slayerUnlockRows.contains(unlockRow);
	}

	/** Empty when the varbit was not read. */
	public Optional<Integer> varbit(String name)
	{
		return Optional.ofNullable(varbits.get(name));
	}
}
