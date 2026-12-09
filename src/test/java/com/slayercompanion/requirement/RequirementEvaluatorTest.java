package com.slayercompanion.requirement;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import com.slayercompanion.data.RuneSupplyData;
import com.slayercompanion.data.Spell.RuneCost;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.data.requirement.AssumptionRequirement;
import com.slayercompanion.data.requirement.CombatLevelRequirement;
import com.slayercompanion.data.requirement.DiaryRequirement;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.MembersRequirement;
import com.slayercompanion.data.requirement.QuestRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.RunesRequirement;
import com.slayercompanion.data.requirement.SkillRequirement;
import com.slayercompanion.data.requirement.SlayerUnlockRequirement;
import com.slayercompanion.data.requirement.SpellbookRequirement;
import com.slayercompanion.data.requirement.UnknownRequirement;
import com.slayercompanion.data.requirement.VarbitRequirement;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.Diary;
import com.slayercompanion.player.PlayerProfile;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class RequirementEvaluatorTest
{
	private static final int LAW = ItemID.LAWRUNE;
	private static final int WATER = ItemID.WATERRUNE;
	private static final int FIRE = ItemID.FIRERUNE;
	private static final int STEAM = ItemID.STEAMRUNE;
	private static final int STAFF_OF_FIRE = ItemID.STAFF_OF_FIRE;
	/** Steam rune counts as water and fire; staff of fire provides fire (wiki Combination runes, Elemental staves). */
	private static final RuneSupplyData RUNES = new RuneSupplyData(
		ImmutableMap.of(STEAM, ImmutableSet.of(WATER, FIRE)), ImmutableMap.of(STAFF_OF_FIRE, ImmutableSet.of(FIRE)));
	private static final Requirement CASTLE_TELEPORT_RUNES = new RunesRequirement(ImmutableList.of(
		new RuneCost(LAW, "Law rune", 2), new RuneCost(WATER, "Water rune", 1), new RuneCost(FIRE, "Fire rune", 1)));

	private static final PlayerProfile PLAYER = PlayerProfile.builder()
		.level(Skill.MAGIC, 50)
		.combatLevel(80)
		.quest(Quest.PRIEST_IN_PERIL, QuestState.FINISHED)
		.quest(Quest.CLIENT_OF_KOUREND, QuestState.IN_PROGRESS)
		.diary(new Diary(DiaryRegion.LUMBRIDGE, DiaryTier.ELITE))
		.spellbook(Optional.of(Spellbook.STANDARD))
		.members(true)
		.slayerUnlockRow(42)
		.varbit("SLAYER_AUTOKILL_GARGOYLES", 1)
		.build();

	private static RequirementResult eval(Requirement r)
	{
		return eval(r, OwnedItems.empty());
	}

	private static RequirementResult eval(Requirement r, OwnedItems owned)
	{
		return RequirementEvaluator.evaluate(r,
			new RequirementContext(PLAYER, owned, ImmutableSet.of(Assumption.HOUSE_FAIRY_RING), RUNES));
	}

	private static void assertStatus(RequirementStatus expected, RequirementResult result)
	{
		assertEquals(result.getReasons().toString(), expected, result.getStatus());
		assertEquals(expected == RequirementStatus.MET, result.getReasons().isEmpty());
	}

	private static OwnedItems owning(int... idQty)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		for (int i = 0; i < idQty.length; i += 2)
		{
			b.add(ItemStorage.BANK, idQty[i], idQty[i + 1]);
		}
		return b.build();
	}

	@Test
	public void skill()
	{
		assertStatus(RequirementStatus.MET, eval(new SkillRequirement(Skill.MAGIC, 48, true)));
		RequirementResult r = eval(new SkillRequirement(Skill.MAGIC, 51, true));
		assertStatus(RequirementStatus.UNMET, r);
		assertEquals("Needs 51 Magic (have 50)", r.getReasons().get(0));
	}

	@Test
	public void quest()
	{
		assertStatus(RequirementStatus.MET, eval(quest(Quest.PRIEST_IN_PERIL, QuestState.FINISHED)));
		assertStatus(RequirementStatus.UNMET, eval(quest(Quest.CLIENT_OF_KOUREND, QuestState.FINISHED)));
		assertStatus(RequirementStatus.MET, eval(quest(Quest.CLIENT_OF_KOUREND, QuestState.IN_PROGRESS)));
		assertStatus(RequirementStatus.MET, eval(quest(Quest.PRIEST_IN_PERIL, QuestState.IN_PROGRESS)));
		assertStatus(RequirementStatus.UNMET, eval(quest(Quest.DRAGON_SLAYER_I, QuestState.IN_PROGRESS)));
		assertStatus(RequirementStatus.UNKNOWN, eval(new QuestRequirement("Not a quest", Optional.empty(),
			QuestState.FINISHED)));
	}

	@Test
	public void combatDiaryMembersUnlocks()
	{
		assertStatus(RequirementStatus.MET, eval(new CombatLevelRequirement(80)));
		assertStatus(RequirementStatus.UNMET, eval(new CombatLevelRequirement(81)));
		assertStatus(RequirementStatus.MET, eval(new DiaryRequirement(DiaryRegion.LUMBRIDGE, DiaryTier.ELITE)));
		RequirementResult diary = eval(new DiaryRequirement(DiaryRegion.WESTERN_PROVINCES, DiaryTier.HARD));
		assertStatus(RequirementStatus.UNMET, diary);
		assertEquals("Needs the Western provinces Hard diary", diary.getReasons().get(0));
		assertStatus(RequirementStatus.MET, eval(MembersRequirement.INSTANCE));
		assertStatus(RequirementStatus.MET, eval(new SlayerUnlockRequirement(42, "Seeing Red", "x")));
		assertStatus(RequirementStatus.UNMET, eval(new SlayerUnlockRequirement(43, "Other", "y")));
		assertStatus(RequirementStatus.MET, eval(new VarbitRequirement("SLAYER_AUTOKILL_GARGOYLES", 1)));
		assertStatus(RequirementStatus.UNMET, eval(new VarbitRequirement("SLAYER_AUTOKILL_GARGOYLES", 0)));
		assertStatus(RequirementStatus.UNKNOWN, eval(new VarbitRequirement("NOT_READ", 1)));
		assertStatus(RequirementStatus.UNKNOWN, eval(new UnknownRequirement("needs a check")));
	}

	@Test
	public void spellbook()
	{
		assertStatus(RequirementStatus.MET, eval(new SpellbookRequirement(Spellbook.STANDARD)));
		assertStatus(RequirementStatus.UNMET, eval(new SpellbookRequirement(Spellbook.ARCEUUS)));
		PlayerProfile unknownBook = PlayerProfile.builder().build();
		assertStatus(RequirementStatus.UNKNOWN, RequirementEvaluator.evaluate(new SpellbookRequirement(
			Spellbook.ARCEUUS), RequirementContext.of(unknownBook, OwnedItems.empty())));
	}

	@Test
	public void item()
	{
		ItemRequirement ring = new ItemRequirement(ImmutableList.of(ItemID.SLAYER_RING_8, ItemID.SLAYER_RING_1), 1,
			Optional.of("Slayer ring"));
		assertStatus(RequirementStatus.MET, eval(ring, owning(ItemID.SLAYER_RING_1, 1)));
		RequirementResult missing = eval(ring);
		assertStatus(RequirementStatus.UNMET, missing);
		assertEquals("Needs Slayer ring", missing.getReasons().get(0));
		assertStatus(RequirementStatus.UNMET, eval(new ItemRequirement(ImmutableList.of(ItemID.ROPE), 2),
			owning(ItemID.ROPE, 1)));
	}

	@Test
	public void runes()
	{
		assertStatus(RequirementStatus.MET, eval(CASTLE_TELEPORT_RUNES, owning(LAW, 2, WATER, 1, FIRE, 1)));
		// Steam runes count as water and fire.
		assertStatus(RequirementStatus.MET, eval(CASTLE_TELEPORT_RUNES, owning(LAW, 2, STEAM, 1)));
		// An owned staff of fire provides fire.
		assertStatus(RequirementStatus.MET, eval(CASTLE_TELEPORT_RUNES, owning(LAW, 2, WATER, 1, STAFF_OF_FIRE, 1)));
		RequirementResult missing = eval(CASTLE_TELEPORT_RUNES, owning(LAW, 1, WATER, 1));
		assertStatus(RequirementStatus.UNMET, missing);
		assertEquals("Needs runes: 2 Law rune, 1 Fire rune", missing.getReasons().get(0));
		// Without rune data (equipment context) combination runes do not count.
		assertStatus(RequirementStatus.UNMET, RequirementEvaluator.evaluate(CASTLE_TELEPORT_RUNES,
			RequirementContext.of(PLAYER, owning(LAW, 2, STEAM, 1))));
	}

	@Test
	public void assumption()
	{
		Requirement ring = new AssumptionRequirement(Assumption.HOUSE_FAIRY_RING);
		assertStatus(RequirementStatus.MET, eval(ring));
		RequirementResult off = RequirementEvaluator.evaluate(ring, RequirementContext.of(PLAYER, OwnedItems.empty()));
		assertStatus(RequirementStatus.UNMET, off);
		assertEquals("Not enabled in config: House fairy ring", off.getReasons().get(0));
	}

	@Test
	public void anyOfAndAll()
	{
		Requirement staffOrDiary = new AnyOfRequirement(ImmutableList.of(
			new ItemRequirement(ImmutableList.of(ItemID.DRAMEN_STAFF), 1, Optional.of("Dramen staff")),
			new DiaryRequirement(DiaryRegion.LUMBRIDGE, DiaryTier.ELITE)));
		assertStatus(RequirementStatus.MET, eval(staffOrDiary));
		Requirement neither = new AnyOfRequirement(ImmutableList.of(
			new ItemRequirement(ImmutableList.of(ItemID.DRAMEN_STAFF), 1, Optional.of("Dramen staff")),
			new DiaryRequirement(DiaryRegion.DESERT, DiaryTier.HARD)));
		RequirementResult unmet = eval(neither);
		assertStatus(RequirementStatus.UNMET, unmet);
		assertEquals("One of: Needs Dramen staff; Needs the Desert Hard diary", unmet.getReasons().get(0));
		assertStatus(RequirementStatus.UNKNOWN, eval(new AnyOfRequirement(ImmutableList.of(
			new DiaryRequirement(DiaryRegion.DESERT, DiaryTier.HARD), new UnknownRequirement("?")))));

		RequirementResult all = RequirementEvaluator.all(ImmutableList.of(new CombatLevelRequirement(99),
			new UnknownRequirement("?"), new SkillRequirement(Skill.MAGIC, 99, true)), contextWithAssumption());
		assertStatus(RequirementStatus.UNMET, all);
		assertEquals("unmet reasons only", 2, all.getReasons().size());
		assertStatus(RequirementStatus.UNKNOWN, RequirementEvaluator.all(ImmutableList.of(
			new CombatLevelRequirement(1), new UnknownRequirement("?")), contextWithAssumption()));
		assertTrue(RequirementEvaluator.all(ImmutableList.of(), contextWithAssumption()).isMet());
	}

	private static RequirementContext contextWithAssumption()
	{
		return new RequirementContext(PLAYER, OwnedItems.empty(), ImmutableSet.of(Assumption.HOUSE_FAIRY_RING), RUNES);
	}

	private static QuestRequirement quest(Quest quest, QuestState state)
	{
		return new QuestRequirement(quest.getName(), Optional.of(quest), state);
	}
}
