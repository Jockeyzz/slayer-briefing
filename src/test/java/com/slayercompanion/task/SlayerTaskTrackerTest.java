package com.slayercompanion.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.TaskKey;
import java.util.Optional;
import java.util.OptionalInt;
import net.runelite.api.GameState;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

/**
 * Layer 4: the tracker against simulated game state for each task lifecycle case.
 */
public class SlayerTaskTrackerTest
{
	// SLAYER_MASTER varbit values, from tasks.json masters[].id (cache SlayerMasterTask rows).
	private static final int TURAEL = 1;
	private static final int DURADEL = 5;
	private static final int NIEVE = 6;
	private static final int KONAR = 8;

	private static final TaskKey COWS = TaskKey.of(6);
	private static final TaskKey ABYSSAL_DEMONS = TaskKey.of(42);
	private static final TaskKey KALPHITES = TaskKey.of(53);
	private static final TaskKey CERBERUS = TaskKey.boss(TaskKey.BOSS_TASK_ID, 20);
	// Konar area 1 = Catacombs of Kourend (tasks.json konarAreas), one of Konar's areas for Abyssal Demons.
	private static final int CATACOMBS = 1;

	@Test
	public void startsLoggedOutWithoutReadingTheGame()
	{
		TrackerHarness h = new TrackerHarness();
		assertSame(TaskState.LOGGED_OUT, h.state());
		assertTrue(h.notifications.isEmpty());
	}

	@Test
	public void loggedInWithoutTaskIsNoTask()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		assertSame(TaskState.NO_TASK, h.state());
		assertEquals(1, h.notifications.size());
	}

	@Test
	public void newAssignmentCapturesEverything()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(ABYSSAL_DEMONS, 150, DURADEL);
		h.fake.runClientThread();

		SlayerTask t = h.task();
		assertEquals(ABYSSAL_DEMONS, t.getKey());
		assertEquals("Abyssal Demons", t.getName());
		assertEquals(150, t.getRemaining());
		assertEquals(OptionalInt.of(150), t.getInitialAmount());
		assertEquals(Optional.of(SlayerMaster.DURADEL), t.getMaster());
		assertFalse(t.getKonarAreaId().isPresent());
		assertEquals(TaskState.active(t), h.lastNotification());
	}

	@Test
	public void loginWithExistingTask()
	{
		TrackerHarness h = new TrackerHarness();
		// The login sync: vars arrive while logging in, then the game state reaches LOGGED_IN.
		h.fake.setGameState(GameState.LOGGING_IN);
		h.assign(KALPHITES, 80, NIEVE);
		h.fake.setVarp(VarPlayerID.SLAYER_COUNT, 42);
		h.fake.setGameState(GameState.LOGGED_IN);
		h.fake.runClientThread();

		assertEquals(KALPHITES, h.task().getKey());
		assertEquals(42, h.task().getRemaining());
		assertEquals(OptionalInt.of(80), h.task().getInitialAmount());
		// One read for the whole sync, no intermediate states.
		assertEquals(1, h.notifications.size());
	}

	@Test
	public void pluginStartedWhileLoggedInReadsExistingTask()
	{
		TrackerHarness h = new TrackerHarness();
		h.fake.setGameStateQuietly(GameState.LOGGED_IN);
		h.fake.setVarpQuietly(VarPlayerID.SLAYER_COUNT, 12);
		h.fake.setVarpQuietly(VarPlayerID.SLAYER_TARGET, COWS.getId());
		h.fake.setVarbitQuietly(VarbitID.SLAYER_MASTER, TURAEL);

		h.tracker.requestRefresh();
		h.fake.runClientThread();

		assertEquals(COWS, h.task().getKey());
		assertEquals(12, h.task().getRemaining());
		assertFalse("SLAYER_COUNT_ORIGINAL unset", h.task().getInitialAmount().isPresent());
	}

	@Test
	public void eachKillUpdatesRemaining()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(COWS, 15, TURAEL);
		h.fake.runClientThread();
		int before = h.notifications.size();

		h.kill();
		h.fake.runClientThread();
		h.kill();
		h.fake.runClientThread();

		assertEquals(13, h.task().getRemaining());
		assertEquals(OptionalInt.of(15), h.task().getInitialAmount());
		assertEquals(before + 2, h.notifications.size());
	}

	@Test
	public void completionClearsTask()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(COWS, 1, TURAEL);
		h.fake.runClientThread();

		h.kill();
		h.fake.runClientThread();

		assertSame(TaskState.NO_TASK, h.state());
		assertSame(TaskState.NO_TASK, h.lastNotification());
	}

	@Test
	public void skippedOrBlockedTaskClears()
	{
		// Cancelling a task (skip or block with points) leaves no task: the count goes to 0.
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(ABYSSAL_DEMONS, 150, DURADEL);
		h.fake.runClientThread();

		h.fake.setVarp(VarPlayerID.SLAYER_COUNT, 0);
		h.fake.runClientThread();

		assertSame(TaskState.NO_TASK, h.state());
	}

	@Test
	public void replacedTaskIsPublishedOnce()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(ABYSSAL_DEMONS, 150, DURADEL);
		h.fake.runClientThread();
		int before = h.notifications.size();

		h.assign(KALPHITES, 120, DURADEL);
		h.fake.runClientThread();

		assertEquals(KALPHITES, h.task().getKey());
		assertEquals(before + 1, h.notifications.size());
	}

	@Test
	public void turaelResetReplacesTaskAndMaster()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(ABYSSAL_DEMONS, 150, DURADEL);
		h.fake.runClientThread();
		h.kill();
		h.fake.runClientThread();

		h.assign(COWS, 20, TURAEL);
		h.fake.runClientThread();

		SlayerTask t = h.task();
		assertEquals(COWS, t.getKey());
		assertEquals(20, t.getRemaining());
		assertEquals(Optional.of(SlayerMaster.TURAEL), t.getMaster());
	}

	@Test
	public void konarAssignedArea()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.fake.setVarp(VarPlayerID.SLAYER_AREA, CATACOMBS);
		h.assign(ABYSSAL_DEMONS, 140, KONAR);
		h.fake.runClientThread();

		assertEquals(OptionalInt.of(CATACOMBS), h.task().getKonarAreaId());
		assertEquals(Optional.of(SlayerMaster.KONAR), h.task().getMaster());
		assertTrue(h.data.konarArea(CATACOMBS).isPresent());

		// The next, non-Konar task clears the area.
		h.fake.setVarp(VarPlayerID.SLAYER_AREA, 0);
		h.assign(KALPHITES, 100, DURADEL);
		h.fake.runClientThread();
		assertFalse(h.task().getKonarAreaId().isPresent());
	}

	@Test
	public void bossTask()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(CERBERUS, 5, DURADEL);
		h.fake.runClientThread();

		SlayerTask t = h.task();
		assertEquals(CERBERUS, t.getKey());
		assertEquals("Cerberus", t.getName());
		assertTrue(t.isKnown());
		assertTrue(t.getDefinition().get().isBoss());
	}

	@Test
	public void bossTaskWithoutBossIdIsTheGenericBossTask()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(TaskKey.of(TaskKey.BOSS_TASK_ID), 5, DURADEL);
		h.fake.runClientThread();

		assertEquals(TaskKey.of(TaskKey.BOSS_TASK_ID), h.task().getKey());
		assertEquals("Boss", h.task().getName());
	}

	@Test
	public void unknownTaskKeepsRawGameName()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.fake.addSlayerTaskRow(9001, "Shiny New Monsters");
		h.assign(TaskKey.of(9001), 50, DURADEL);
		h.fake.runClientThread();

		SlayerTask t = h.task();
		assertFalse(t.isKnown());
		assertEquals("Shiny New Monsters", t.getName());
		assertEquals(50, t.getRemaining());
	}

	@Test
	public void unknownTaskWithoutDbRowIsLabelledById()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(TaskKey.of(9002), 50, DURADEL);
		h.fake.runClientThread();

		assertFalse(h.task().isKnown());
		assertEquals("Unknown task (id 9002)", h.task().getName());
	}

	@Test
	public void unknownBossSublistIsUnknown()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(TaskKey.boss(TaskKey.BOSS_TASK_ID, 999), 3, DURADEL);
		h.fake.runClientThread();

		assertFalse(h.task().isKnown());
		assertEquals(TaskKey.boss(TaskKey.BOSS_TASK_ID, 999), h.task().getKey());
	}

	@Test
	public void gameNameDisagreeingWithDataIsUnknown()
	{
		// A renumbered task: id 6 is no longer Cows in the game. Showing cow advice would be a guess.
		TrackerHarness h = new TrackerHarness(false).loggedIn();
		h.fake.addSlayerTaskRow(COWS.getId(), "Moss Giants");
		h.assign(COWS, 30, TURAEL);
		h.fake.runClientThread();

		assertFalse(h.task().isKnown());
		assertEquals("Moss Giants", h.task().getName());
	}

	@Test
	public void caseOnlyDifferenceStillResolves()
	{
		TrackerHarness h = new TrackerHarness(false).loggedIn();
		h.fake.addSlayerTaskRow(COWS.getId(), "COWS");
		h.assign(COWS, 10, TURAEL);
		h.fake.runClientThread();

		assertTrue(h.task().isKnown());
		assertEquals("COWS", h.task().getName());
	}

	@Test
	public void missingDbRowFallsBackToDataName()
	{
		TrackerHarness h = new TrackerHarness(false).loggedIn();
		h.assign(COWS, 10, TURAEL);
		h.fake.runClientThread();

		assertTrue(h.task().isKnown());
		assertEquals("Cows", h.task().getName());
	}

	@Test
	public void initialAmountAppliesAmountModifier()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.fake.setVarbit(VarbitID.SLAYER_MODIFIER_ID, 2);
		h.fake.setVarbit(VarbitID.SLAYER_MODIFIER_VALUE, 30);
		h.assign(ABYSSAL_DEMONS, 200, 10);
		h.fake.runClientThread();
		assertEquals(OptionalInt.of(230), h.task().getInitialAmount());
		assertEquals(Optional.of(SlayerMaster.MORTIMER), h.task().getMaster());

		h.fake.setVarbit(VarbitID.SLAYER_MODIFIER_NEGATIVE, 1);
		h.fake.runClientThread();
		assertEquals(OptionalInt.of(170), h.task().getInitialAmount());

		// Other modifier ids leave the amount alone (core plugin behaviour).
		h.fake.setVarbit(VarbitID.SLAYER_MODIFIER_ID, 1);
		h.fake.runClientThread();
		assertEquals(OptionalInt.of(200), h.task().getInitialAmount());
	}

	@Test
	public void unknownMasterValueIsEmpty()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(COWS, 10, 77);
		h.fake.runClientThread();
		assertFalse(h.task().getMaster().isPresent());
	}

	@Test
	public void logoutClears()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(COWS, 10, TURAEL);
		h.fake.runClientThread();

		h.fake.setGameState(GameState.LOGIN_SCREEN);

		assertSame(TaskState.LOGGED_OUT, h.state());
		assertSame(TaskState.LOGGED_OUT, h.lastNotification());
	}

	@Test
	public void hoppingKeepsTaskWithoutNotifications()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(ABYSSAL_DEMONS, 150, DURADEL);
		h.fake.runClientThread();
		int before = h.notifications.size();
		SlayerTask task = h.task();

		h.fake.setGameState(GameState.HOPPING);
		h.fake.setGameState(GameState.LOADING);
		assertEquals(task, h.task());
		h.fake.setGameState(GameState.LOGGED_IN);
		h.fake.runClientThread();

		assertEquals(task, h.task());
		assertEquals(before, h.notifications.size());
	}

	@Test
	public void connectionLostKeepsTask()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(COWS, 10, TURAEL);
		h.fake.runClientThread();

		h.fake.setGameState(GameState.CONNECTION_LOST);

		assertEquals(COWS, h.task().getKey());
	}

	@Test
	public void switchingAccountsNeverCarriesTaskOver()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(ABYSSAL_DEMONS, 150, DURADEL);
		h.fake.runClientThread();

		h.fake.setGameState(GameState.LOGIN_SCREEN);
		h.fake.clearVars();
		h.fake.setGameState(GameState.LOGGING_IN);
		h.fake.setGameState(GameState.LOGGED_IN);
		h.fake.runClientThread();
		assertSame("second account has no task", TaskState.NO_TASK, h.state());

		h.fake.setGameState(GameState.LOGIN_SCREEN);
		h.fake.setGameState(GameState.LOGGING_IN);
		h.assign(COWS, 25, TURAEL);
		h.fake.setGameState(GameState.LOGGED_IN);
		h.fake.runClientThread();
		assertEquals(COWS, h.task().getKey());
	}

	@Test
	public void reloginWithUnchangedVarsReadsAgain()
	{
		// Same account, vars kept by the client: no VarbitChanged arrives, the LOGGED_IN read restores the task.
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(COWS, 10, TURAEL);
		h.fake.runClientThread();

		h.fake.setGameState(GameState.LOGIN_SCREEN);
		h.fake.setGameState(GameState.LOGGING_IN);
		h.fake.setGameState(GameState.LOGGED_IN);
		h.fake.runClientThread();

		assertEquals(COWS, h.task().getKey());
	}

	@Test
	public void identicalVarUpdatesNotifyOnce()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		int before = h.notifications.size();

		for (int i = 0; i < 50; i++)
		{
			h.assign(COWS, 10, TURAEL);
		}
		assertEquals("one deferred read for the whole burst", 1, h.fake.pendingClientThreadWork());
		h.fake.runClientThread();

		for (int i = 0; i < 20; i++)
		{
			h.fake.setVarp(VarPlayerID.SLAYER_COUNT, 10);
			h.fake.runClientThread();
		}

		assertEquals(before + 1, h.notifications.size());
	}

	@Test
	public void unrelatedVarsAreIgnored()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.fake.setVarbit(VarbitID.SLAYER_POINTS, 500);
		h.fake.setVarp(VarPlayerID.SLAYER_MORTIMER_TASKS_COMPLETED, 3);
		assertEquals(0, h.fake.pendingClientThreadWork());
	}

	@Test
	public void waitsForGameDataThenReads()
	{
		TrackerHarness h = new TrackerHarness();
		when(h.provider.get()).thenReturn(Optional.empty());
		h.loggedIn();
		h.assign(COWS, 10, TURAEL);
		h.fake.runClientThread();
		assertSame("no data: nothing published", TaskState.LOGGED_OUT, h.state());

		when(h.provider.get()).thenReturn(Optional.of(h.data));
		h.tracker.requestRefresh();
		h.fake.runClientThread();
		assertEquals(COWS, h.task().getKey());
	}

	@Test
	public void refreshWhileNotLoggedInDoesNothing()
	{
		TrackerHarness h = new TrackerHarness();
		h.fake.setVarpQuietly(VarPlayerID.SLAYER_COUNT, 10);
		h.tracker.requestRefresh();
		h.fake.runClientThread();
		assertSame(TaskState.LOGGED_OUT, h.state());
	}

	@Test
	public void resetForgetsSilently()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(COWS, 10, TURAEL);
		h.fake.runClientThread();
		int before = h.notifications.size();

		h.tracker.reset();

		assertSame(TaskState.LOGGED_OUT, h.state());
		assertEquals(before, h.notifications.size());
	}
}
