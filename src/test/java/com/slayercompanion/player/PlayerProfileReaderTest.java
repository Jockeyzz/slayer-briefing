package com.slayercompanion.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.FakeClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.GameState;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public class PlayerProfileReaderTest
{
	/** SlayerUnlock rows (cache rev243): id → COL_BIT. */
	private static final int SEEING_RED = 6408;
	private static final int WATCH_THE_BIRDIE = 6410;
	private static final int I_SEE_DRAGONS = 16388;
	private static final int GARGOYLE_SMASHER = 6392;

	private final GameData data = TestGameData.get();
	private final FakeClient fake = new FakeClient();
	private final GameDataProvider provider = mock(GameDataProvider.class);
	private final PlayerProfileReader reader = new PlayerProfileReader(fake.client(), fake.clientThread(), provider);
	private final List<Optional<PlayerProfile>> notifications = new ArrayList<>();

	public PlayerProfileReaderTest()
	{
		when(provider.get()).thenReturn(Optional.of(data));
		fake.register(reader);
		reader.addListener(notifications::add);
		addUnlockRow(GARGOYLE_SMASHER, 0);
		addUnlockRow(WATCH_THE_BIRDIE, 17);
		addUnlockRow(SEEING_RED, 34);
		addUnlockRow(I_SEE_DRAGONS, 65);
	}

	private void addUnlockRow(int row, int bit)
	{
		fake.addDbRowWithId(DBTableID.SlayerUnlock.ID, row, Map.of(DBTableID.SlayerUnlock.COL_BIT, new Object[]{bit}));
	}

	private PlayerProfile login()
	{
		fake.setGameState(GameState.LOGGING_IN);
		fake.setGameState(GameState.LOGGED_IN);
		fake.tick();
		return profile();
	}

	private PlayerProfile profile()
	{
		return reader.getProfile().orElseThrow(() -> new AssertionError("no profile"));
	}

	@Test
	public void emptyWhileLoggedOut()
	{
		fake.tick();
		assertEquals(Optional.empty(), reader.getProfile());
		assertTrue(notifications.isEmpty());
	}

	@Test
	public void mapsRealLevelsAndCombatLevel()
	{
		for (Skill s : Skill.values())
		{
			fake.setRealLevelQuietly(s, 99);
		}
		fake.setRealLevelQuietly(Skill.SLAYER, 87);
		PlayerProfile p = login();
		assertEquals(87, p.level(Skill.SLAYER));
		assertEquals(99, p.level(Skill.SAILING));
		// Wiki Combat level formula: 99 in every combat skill gives 126.
		assertEquals(126, p.getCombatLevel());
	}

	@Test
	public void freshAccountDefaults()
	{
		PlayerProfile p = login();
		assertEquals(1, p.level(Skill.ATTACK));
		assertEquals(10, p.level(Skill.HITPOINTS));
		assertEquals(3, p.getCombatLevel());
		assertEquals(AccountType.NORMAL, p.getAccountType());
		assertEquals(Optional.of(Spellbook.STANDARD), p.getSpellbook());
		assertTrue(p.getDiaries().isEmpty());
		assertTrue(p.getSlayerUnlockRows().isEmpty());
		assertFalse(p.isMembers());
	}

	@Test
	public void readsEveryQuestTheDataReferences()
	{
		fake.setQuestState(Quest.DRAGON_SLAYER_I, QuestState.FINISHED);
		fake.setQuestState(Quest.MONKEY_MADNESS_I, QuestState.IN_PROGRESS);
		PlayerProfile p = login();
		assertEquals(QuestState.FINISHED, p.questState(Quest.DRAGON_SLAYER_I));
		assertEquals(QuestState.IN_PROGRESS, p.questState(Quest.MONKEY_MADNESS_I));
		assertEquals(QuestState.NOT_STARTED, p.questState(Quest.LOST_CITY));
		assertEquals(data.referencedQuests(), p.getQuests().keySet());
		assertTrue("quests the data uses: " + data.referencedQuests(), data.referencedQuests().size() >= 21);
		assertEquals(data.referencedQuests().size(), fake.scriptRuns());
	}

	@Test
	public void withoutDataQuestsAreNotRead()
	{
		when(provider.get()).thenReturn(Optional.empty());
		PlayerProfile p = login();
		assertTrue(p.getQuests().isEmpty());
		assertEquals(0, fake.scriptRuns());
	}

	@Test
	public void mapsAccountTypes()
	{
		AccountType[] expected = {
			AccountType.NORMAL, AccountType.IRONMAN, AccountType.ULTIMATE_IRONMAN, AccountType.HARDCORE_IRONMAN,
			AccountType.GROUP_IRONMAN, AccountType.HARDCORE_GROUP_IRONMAN, AccountType.UNRANKED_GROUP_IRONMAN,
		};
		login();
		for (int value = 0; value < expected.length; value++)
		{
			fake.setVarbit(VarbitID.IRONMAN, value);
			untilVarRead();
			assertEquals(expected[value], profile().getAccountType());
		}
		fake.setVarbit(VarbitID.IRONMAN, 9);
		untilVarRead();
		assertEquals(AccountType.NORMAL, profile().getAccountType());
	}

	@Test
	public void mapsSpellbooks()
	{
		Spellbook[] expected = {Spellbook.STANDARD, Spellbook.ANCIENT, Spellbook.LUNAR, Spellbook.ARCEUUS};
		login();
		for (int value = 0; value < expected.length; value++)
		{
			fake.setVarbit(VarbitID.SPELLBOOK, value);
			untilVarRead();
			assertEquals(Optional.of(expected[value]), profile().getSpellbook());
		}
		fake.setVarbit(VarbitID.SPELLBOOK, 4);
		untilVarRead();
		assertEquals(Optional.empty(), profile().getSpellbook());
	}

	@Test
	public void readsDiaries()
	{
		fake.setVarbitQuietly(VarbitID.WESTERN_DIARY_HARD_COMPLETE, 1);
		fake.setVarbitQuietly(VarbitID.KOUREND_DIARY_ELITE_COMPLETE, 1);
		fake.setVarbitQuietly(VarbitID.ATJUN_EASY_DONE, 2);
		fake.setVarbitQuietly(VarbitID.ATJUN_MED_DONE, 1);
		fake.setVarbitQuietly(VarbitID.KARAMJA_DIARY_ELITE_COMPLETE, 1);
		PlayerProfile p = login();
		assertEquals(4, p.getDiaries().size());
		assertTrue(p.hasDiary(new Diary(DiaryRegion.WESTERN_PROVINCES, DiaryTier.HARD)));
		assertFalse("tiers are separate varbits", p.hasDiary(new Diary(DiaryRegion.WESTERN_PROVINCES, DiaryTier.EASY)));
		assertTrue(p.hasDiary(new Diary(DiaryRegion.KOUREND, DiaryTier.ELITE)));
		assertTrue(p.hasDiary(new Diary(DiaryRegion.KARAMJA, DiaryTier.EASY)));
		assertFalse("ATJUN 1 is not done", p.hasDiary(new Diary(DiaryRegion.KARAMJA, DiaryTier.MEDIUM)));
		assertTrue(p.hasDiary(new Diary(DiaryRegion.KARAMJA, DiaryTier.ELITE)));
	}

	@Test
	public void readsSlayerUnlocksFromTheGamesTableBits()
	{
		// Gargoyle Smasher bit 0 and Watch the Birdie bit 17 on varp 1076; Seeing Red bit 34 = varp 1344 bit 2;
		// I see Dragons bit 65 = varp 5587 bit 1.
		fake.setVarpQuietly(VarPlayerID.SLAYER_REWARDS_UNLOCKS, (1 << 17) | (1 << 3));
		fake.setVarpQuietly(VarPlayerID.SLAYER_REWARDS_UNLOCKS1, 1 << 2);
		fake.setVarpQuietly(VarPlayerID.SLAYER_REWARDS_UNLOCKS2, 1 << 1);
		PlayerProfile p = login();
		assertEquals(Set.of(WATCH_THE_BIRDIE, SEEING_RED, I_SEE_DRAGONS), p.getSlayerUnlockRows());
		assertTrue("data's unlock rows match the game's", data.slayerUnlocks().stream()
			.anyMatch(u -> u.getUnlockRow() == SEEING_RED && u.getGameval().equals("slayer_rewards_unlock_reddragons")));
	}

	@Test
	public void unlockBitBeyondKnownVarpsIsNotUnlocked()
	{
		addUnlockRow(99999, 96);
		fake.setVarpQuietly(VarPlayerID.SLAYER_REWARDS_UNLOCKS, -1);
		PlayerProfile p = login();
		assertFalse(p.hasSlayerUnlock(99999));
		assertTrue(p.hasSlayerUnlock(GARGOYLE_SMASHER));
	}

	@Test
	public void membersFromWorldType()
	{
		fake.setWorldTypes(WorldType.MEMBERS);
		assertTrue(login().isMembers());
	}

	@Test
	public void levelUpUpdatesOnTheNextTick()
	{
		login();
		int before = notifications.size();
		fake.setRealLevel(Skill.SLAYER, 50);
		assertEquals("no read before the tick", 1, profile().level(Skill.SLAYER));
		fake.tick();
		assertEquals(50, profile().level(Skill.SLAYER));
		assertEquals(before + 1, notifications.size());
	}

	@Test
	public void varChangesAreReadAtMostEveryFewTicks()
	{
		login();
		int runs = fake.scriptRuns();
		int before = notifications.size();
		for (int tick = 0; tick < PlayerProfileReader.VAR_READ_INTERVAL_TICKS; tick++)
		{
			// Vars change on nearly every tick in play; each read runs a client script per quest.
			for (int i = 0; i < 40; i++)
			{
				fake.setVarp(1000 + i, tick * 100 + i);
			}
			fake.tick();
		}
		assertEquals("one read", runs + data.referencedQuests().size(), fake.scriptRuns());
		assertEquals("unrelated vars change nothing", before, notifications.size());
	}

	@Test
	public void questCompletedLaterIsPickedUpByItsVarChange()
	{
		login();
		fake.setQuestState(Quest.DRAGON_SLAYER_I, QuestState.FINISHED);
		// Quest progress is stored in vars, so finishing a quest changes some var; any var change triggers a read.
		fake.setVarp(1000, 1);
		untilVarRead();
		assertEquals(QuestState.FINISHED, profile().questState(Quest.DRAGON_SLAYER_I));
	}

	@Test
	public void logoutClearsAndReloginRereads()
	{
		fake.setRealLevelQuietly(Skill.SLAYER, 70);
		login();
		fake.setGameState(GameState.LOGIN_SCREEN);
		assertEquals(Optional.empty(), reader.getProfile());
		assertEquals(Optional.empty(), notifications.get(notifications.size() - 1));

		// Vars unchanged since last session post no events; the reader still reads after login.
		assertEquals(70, login().level(Skill.SLAYER));
	}

	@Test
	public void startWhileLoggedIn()
	{
		fake.setGameStateQuietly(GameState.LOGGED_IN);
		fake.setRealLevelQuietly(Skill.SLAYER, 60);
		reader.requestRefresh();
		reader.requestRefresh();
		assertEquals("requests share one read", 1, fake.pendingClientThreadWork());
		fake.runClientThread();
		assertEquals(60, profile().level(Skill.SLAYER));
	}

	/** Ticks until a var-only change has been read (they are read at most every few ticks). */
	private void untilVarRead()
	{
		for (int i = 0; i < PlayerProfileReader.VAR_READ_INTERVAL_TICKS; i++)
		{
			fake.tick();
		}
	}
}
