package com.slayercompanion.fixtures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.CombatLevelRequirement;
import com.slayercompanion.data.requirement.DiaryRequirement;
import com.slayercompanion.data.requirement.QuestRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.SkillRequirement;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.player.Diary;
import com.slayercompanion.player.PlayerProfile;
import java.io.File;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;

public class ArchetypeFixturesTest
{
	private final GameData data = TestGameData.get();

	@Test
	public void everyFixtureFileIsListedAndLoads()
	{
		File dir = new File("src/test/resources/profiles");
		String[] files = dir.list((d, n) -> n.endsWith(".json"));
		assertEquals(Archetypes.NAMES.size(), files == null ? -1 : files.length);
		for (Archetype a : Archetypes.all())
		{
			assertFalse(a.getName() + " owns items", a.getItems().itemIds().isEmpty());
			assertTrue(a.getName() + " bank known", a.getItems().isBankKnown());
		}
	}

	@Test
	public void combatLevelFollowsTheWikiFormula()
	{
		// https://oldschool.runescape.wiki/w/Combat_level: base = (Def + HP + floor(Prayer/2)) / 4, plus 0.325 times
		// the highest of Att + Str, floor(1.5 Ranged), floor(1.5 Magic); the total is rounded down.
		for (Archetype a : Archetypes.all())
		{
			PlayerProfile p = a.getProfile();
			double base = 0.25 * (p.level(Skill.DEFENCE) + p.level(Skill.HITPOINTS) + p.level(Skill.PRAYER) / 2);
			int best = Math.max(p.level(Skill.ATTACK) + p.level(Skill.STRENGTH),
				Math.max(p.level(Skill.RANGED) * 3 / 2, p.level(Skill.MAGIC) * 3 / 2));
			assertEquals(a.getName(), (int) Math.floor(base + 0.325 * best), p.getCombatLevel());
		}
	}

	@Test
	public void wornItemsAreEquippableAndFillDistinctSlots()
	{
		for (Archetype a : Archetypes.all())
		{
			EnumSet<EquipmentSlot> slots = EnumSet.noneOf(EquipmentSlot.class);
			for (int id : a.getItems().contents(ItemStorage.WORN).keySet())
			{
				EquipmentItem item = data.equipment(id).orElseThrow(AssertionError::new);
				assertTrue(a.getName() + " wears two items in " + item.getSlot(), slots.add(item.getSlot()));
				List<String> unmet = new ArrayList<>();
				ImmutableList<Requirement> reqs = item.getRequirements().orElse(null);
				assertTrue(a.getName() + " " + item.getName() + " has unknown requirements", reqs != null);
				reqs.forEach(r -> check(a.getProfile(), r, unmet));
				assertTrue(a.getName() + " cannot wear " + item.getName() + ": " + unmet, unmet.isEmpty());
			}
		}
	}

	@Test
	public void archetypesHaveTheirDefiningTraits()
	{
		Archetype fresh = Archetypes.freshIronman();
		Archetype midMain = Archetypes.midMain();
		Archetype midIron = Archetypes.midIronman();
		Archetype maxed = Archetypes.maxedMain();
		assertTrue(fresh.getProfile().getAccountType().isIronman());
		assertTrue(midIron.getProfile().getAccountType().isIronman());
		assertFalse(midMain.getProfile().getAccountType().isIronman());
		assertFalse(maxed.getProfile().getAccountType().isIronman());
		assertTrue(fresh.getItems().itemIds().size() < midIron.getItems().itemIds().size());
		for (Skill skill : Skill.values())
		{
			// OVERALL is a deprecated pseudo-skill; compare by name to avoid the deprecation warning.
			if (!"OVERALL".equals(skill.name()))
			{
				assertEquals(skill.getName(), 99, maxed.getProfile().level(skill));
			}
		}
		assertEquals(QuestState.FINISHED, maxed.getProfile().questState(Quest.DRAGON_SLAYER_II));
		assertEquals(data.slayerUnlocks().size(), maxed.getProfile().getSlayerUnlockRows().size());
		assertFalse(midIron.getItems().contents(ItemStorage.RUNE_POUCH).isEmpty());
		for (Map.Entry<Integer, Integer> e : midMain.getItems().contents(ItemStorage.WORN).entrySet())
		{
			assertEquals(1, (int) e.getValue());
		}
	}

	private static void check(PlayerProfile p, Requirement r, List<String> unmet)
	{
		if (r instanceof SkillRequirement)
		{
			SkillRequirement s = (SkillRequirement) r;
			if (p.level(s.getSkill()) < s.getLevel())
			{
				unmet.add(s.toString());
			}
		}
		else if (r instanceof QuestRequirement)
		{
			QuestRequirement q = (QuestRequirement) r;
			if (!q.getQuest().isPresent() || p.questState(q.getQuest().get()) != QuestState.FINISHED)
			{
				unmet.add(q.toString());
			}
		}
		else if (r instanceof CombatLevelRequirement)
		{
			if (p.getCombatLevel() < ((CombatLevelRequirement) r).getLevel())
			{
				unmet.add(r.toString());
			}
		}
		else if (r instanceof DiaryRequirement)
		{
			DiaryRequirement d = (DiaryRequirement) r;
			if (!p.hasDiary(new Diary(d.getRegion(), d.getTier())))
			{
				unmet.add(r.toString());
			}
		}
		else if (r instanceof AnyOfRequirement)
		{
			List<String> nested = new ArrayList<>();
			boolean any = false;
			for (Requirement o : ((AnyOfRequirement) r).getOf())
			{
				List<String> one = new ArrayList<>();
				check(p, o, one);
				any |= one.isEmpty();
				nested.addAll(one);
			}
			if (!any)
			{
				unmet.add("anyOf " + nested);
			}
		}
		else
		{
			unmet.add("not checkable here: " + r);
		}
	}
}
