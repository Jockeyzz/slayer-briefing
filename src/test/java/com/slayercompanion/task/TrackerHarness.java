package com.slayercompanion.task;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.FakeClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.runelite.api.GameState;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/**
 * A {@link SlayerTaskTracker} on a {@link FakeClient} seeded with the real data's DB rows, recording every
 * notification.
 */
final class TrackerHarness
{
	final GameData data = TestGameData.get();
	final FakeClient fake = new FakeClient();
	final GameDataProvider provider = mock(GameDataProvider.class);
	final SlayerTaskTracker tracker = new SlayerTaskTracker(fake.client(), fake.clientThread(), provider);
	final List<TaskState> notifications = new ArrayList<>();

	TrackerHarness()
	{
		this(true);
	}

	/** @param seedDbTables false to start with empty game DB tables, for tests that add their own rows */
	TrackerHarness(boolean seedDbTables)
	{
		when(provider.get()).thenReturn(Optional.of(data));
		if (seedDbTables)
		{
			fake.seedSlayerTables(data);
		}
		fake.register(tracker);
		tracker.addListener(notifications::add);
	}

	/** Login screen → logged in, with nothing assigned yet. */
	TrackerHarness loggedIn()
	{
		fake.setGameState(GameState.LOGGING_IN);
		fake.setGameState(GameState.LOGGED_IN);
		fake.runClientThread();
		return this;
	}

	/** The var changes a new assignment makes, in the order count-then-target the client may deliver them. */
	void assign(TaskKey key, int amount, int masterGameId)
	{
		fake.setVarbit(VarbitID.SLAYER_MASTER, masterGameId);
		fake.setVarp(VarPlayerID.SLAYER_COUNT, amount);
		fake.setVarp(VarPlayerID.SLAYER_COUNT_ORIGINAL, amount);
		fake.setVarp(VarPlayerID.SLAYER_TARGET, key.getId());
		fake.setVarbit(VarbitID.SLAYER_TARGET_BOSSID, key.getBossSublistId().orElse(0));
	}

	void kill()
	{
		fake.setVarp(VarPlayerID.SLAYER_COUNT, fake.client().getVarpValue(VarPlayerID.SLAYER_COUNT) - 1);
	}

	TaskState state()
	{
		return tracker.getState();
	}

	SlayerTask task()
	{
		return tracker.getState().getTask().orElseThrow(() -> new AssertionError("no task: " + tracker.getState()));
	}

	TaskState lastNotification()
	{
		return notifications.get(notifications.size() - 1);
	}
}
