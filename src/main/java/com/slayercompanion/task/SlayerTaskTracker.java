package com.slayercompanion.task;

import com.google.common.annotations.VisibleForTesting;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskKey;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;

/**
 * Turns the game's slayer vars into a {@link TaskState}, the same values the core Slayer plugin reads
 * ({@code docs/research/slayer-task-detection.md}) without depending on that plugin being enabled.
 *
 * <p>Register on the event bus. Game reads happen on the client thread; listeners are called there too, only when
 * the state actually changes. {@link #getState()} may be read from any thread.</p>
 */
@Slf4j
@Singleton
public class SlayerTaskTracker
{
	private static final Set<Integer> TASK_VARPS = Set.of(
		VarPlayerID.SLAYER_COUNT,
		VarPlayerID.SLAYER_TARGET,
		VarPlayerID.SLAYER_AREA,
		VarPlayerID.SLAYER_COUNT_ORIGINAL);

	// SLAYER_MASTER is not in the core plugin's list; we show the master, so a master change must refresh too.
	private static final Set<Integer> TASK_VARBITS = Set.of(
		VarbitID.SLAYER_TARGET_BOSSID,
		VarbitID.SLAYER_MODIFIER_ID,
		VarbitID.SLAYER_MODIFIER_VALUE,
		VarbitID.SLAYER_MODIFIER_NEGATIVE,
		VarbitID.SLAYER_MASTER);

	/** {@code SLAYER_MODIFIER_ID} value for which the core plugin adjusts the initial amount (meaning undocumented). */
	private static final int AMOUNT_MODIFIER_ID = 2;

	private final Client client;
	private final ClientThread clientThread;
	private final GameDataProvider dataProvider;
	private final List<Consumer<TaskState>> listeners = new CopyOnWriteArrayList<>();

	private volatile TaskState state = TaskState.LOGGED_OUT;
	// Coalesces bursts of var changes (login sync, new assignment) into one read.
	private final AtomicBoolean refreshScheduled = new AtomicBoolean();
	// Client thread only.
	private TaskKey lastMismatchLogged;

	@Inject
	public SlayerTaskTracker(Client client, ClientThread clientThread, GameDataProvider dataProvider)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.dataProvider = dataProvider;
	}

	public TaskState getState()
	{
		return state;
	}

	/** Called on the client thread with each new state. */
	public void addListener(Consumer<TaskState> listener)
	{
		listeners.add(listener);
	}

	public void removeListener(Consumer<TaskState> listener)
	{
		listeners.remove(listener);
	}

	/** For leak tests: listeners currently registered. */
	@VisibleForTesting
	public int listenerCount()
	{
		return listeners.size();
	}

	/**
	 * Schedules one read of the game state on the client thread; callable from any thread (plugin start, data
	 * loaded). Requests made before the read runs share it.
	 */
	public void requestRefresh()
	{
		if (refreshScheduled.compareAndSet(false, true))
		{
			clientThread.invokeLater(() ->
			{
				refreshScheduled.set(false);
				refresh();
			});
		}
	}

	/** Forgets the task without notifying, for plugin shutdown. */
	public void reset()
	{
		state = TaskState.LOGGED_OUT;
		lastMismatchLogged = null;
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (TASK_VARPS.contains(event.getVarpId()) || TASK_VARBITS.contains(event.getVarbitId()))
		{
			requestRefresh();
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState gameState = event.getGameState();
		switch (gameState)
		{
			case LOGIN_SCREEN:
			case LOGIN_SCREEN_AUTHENTICATOR:
			case LOGGING_IN:
				// A different account may log in next; never carry a task across.
				publish(TaskState.LOGGED_OUT);
				break;
			case LOGGED_IN:
				// Vars that did not change across a hop or re-login fire no VarbitChanged, so read once explicitly.
				requestRefresh();
				break;
			default:
				// HOPPING, LOADING, CONNECTION_LOST: keep the task; it is still the same account.
				break;
		}
	}

	private void refresh()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		Optional<GameData> data = dataProvider.get();
		if (!data.isPresent())
		{
			// Without data every task would look unknown; the plugin requests a refresh once loading finishes.
			return;
		}
		publish(read(data.get()));
	}

	private TaskState read(GameData data)
	{
		int remaining = client.getVarpValue(VarPlayerID.SLAYER_COUNT);
		if (remaining <= 0)
		{
			return TaskState.NO_TASK;
		}

		int target = client.getVarpValue(VarPlayerID.SLAYER_TARGET);
		TaskKey key;
		Optional<String> gameName;
		if (target == TaskKey.BOSS_TASK_ID)
		{
			int bossId = client.getVarbitValue(VarbitID.SLAYER_TARGET_BOSSID);
			key = bossId > 0 ? TaskKey.boss(target, bossId) : TaskKey.of(target);
			gameName = bossTaskName(bossId);
		}
		else
		{
			key = TaskKey.of(target);
			gameName = firstRow(DBTableID.SlayerTask.ID, DBTableID.SlayerTask.COL_ID, target).flatMap(this::taskName);
		}

		Optional<SlayerTaskDef> def = data.task(key);
		if (def.isPresent() && gameName.isPresent() && !def.get().getName().equalsIgnoreCase(gameName.get()))
		{
			// Same id, different name: the game renumbered tasks since our data was generated. Resolving by id
			// would show advice for the wrong monster.
			if (!key.equals(lastMismatchLogged))
			{
				lastMismatchLogged = key;
				log.warn("Slayer task {} is \"{}\" in game but \"{}\" in bundled data; treating as unknown",
					key, gameName.get(), def.get().getName());
			}
			def = Optional.empty();
		}

		String name = gameName.isPresent() ? gameName.get()
			: def.map(SlayerTaskDef::getName).orElse("Unknown task (id " + target + ")");
		int area = client.getVarpValue(VarPlayerID.SLAYER_AREA);
		Optional<SlayerMaster> master = data.masterByGameId(client.getVarbitValue(VarbitID.SLAYER_MASTER));

		return TaskState.active(SlayerTask.builder()
			.key(key)
			.name(name)
			.definition(def)
			.remaining(remaining)
			.initialAmount(initialAmount())
			.master(master)
			.konarAreaId(area > 0 ? OptionalInt.of(area) : OptionalInt.empty())
			.build());
	}

	private Optional<String> bossTaskName(int bossId)
	{
		return firstRow(DBTableID.SlayerTaskSublist.ID, DBTableID.SlayerTaskSublist.COL_TASK_SUBTABLE_ID, bossId)
			.flatMap(row -> field(row, DBTableID.SlayerTaskSublist.COL_TASK))
			.filter(Integer.class::isInstance)
			.map(Integer.class::cast)
			.flatMap(this::taskName);
	}

	private Optional<String> taskName(int taskRow)
	{
		return field(taskRow, DBTableID.SlayerTask.COL_NAME_UPPERCASE)
			.filter(String.class::isInstance)
			.map(String.class::cast);
	}

	private OptionalInt initialAmount()
	{
		int initial = client.getVarpValue(VarPlayerID.SLAYER_COUNT_ORIGINAL);
		if (client.getVarbitValue(VarbitID.SLAYER_MODIFIER_ID) == AMOUNT_MODIFIER_ID)
		{
			int value = client.getVarbitValue(VarbitID.SLAYER_MODIFIER_VALUE);
			initial += client.getVarbitValue(VarbitID.SLAYER_MODIFIER_NEGATIVE) == 1 ? -value : value;
		}
		return initial > 0 ? OptionalInt.of(initial) : OptionalInt.empty();
	}

	private Optional<Integer> firstRow(int table, int column, int value)
	{
		List<Integer> rows = client.getDBRowsByValue(table, column, 0, value);
		return rows == null || rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0));
	}

	private Optional<Object> field(int row, int column)
	{
		Object[] values = client.getDBTableField(row, column, 0);
		return values == null || values.length == 0 ? Optional.empty() : Optional.ofNullable(values[0]);
	}

	private static String describe(TaskState s)
	{
		if (!s.getTask().isPresent())
		{
			return s.getStatus().toString();
		}
		SlayerTask t = s.getTask().get();
		return String.format("%s \"%s\" (%s) remaining=%d initial=%s master=%s konarArea=%s",
			t.getKey(), t.getName(), t.isKnown() ? "known" : "UNKNOWN", t.getRemaining(), t.getInitialAmount(),
			t.getMaster(), t.getKonarAreaId());
	}

	private void publish(TaskState next)
	{
		if (next.equals(state))
		{
			return;
		}
		state = next;
		log.debug("Slayer task state: {}", describe(next));
		for (Consumer<TaskState> listener : listeners)
		{
			listener.accept(next);
		}
	}
}
