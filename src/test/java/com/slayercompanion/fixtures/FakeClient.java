package com.slayercompanion.fixtures;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskKey;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.ScriptID;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.DBTableID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;

/**
 * A Mockito-backed game client for layer-4 tests: holds var values, game state and DB table rows, posts the
 * events the real client would post through a real {@link EventBus}, and queues client-thread work until
 * {@link #runClientThread()} so tests control when deferred reads happen.
 *
 * <p>Setters change the value and post the event; nothing reads it until the client thread runs.</p>
 */
public final class FakeClient
{
	private final Client client = mock(Client.class);
	private final ClientThread clientThread = mock(ClientThread.class);
	// The real bus logs and swallows subscriber exceptions; tests must see them.
	private final EventBus eventBus = new EventBus(e ->
	{
		throw new AssertionError("subscriber threw", e);
	});
	private final Map<Integer, Integer> varps = new HashMap<>();
	private final Map<Integer, Integer> varbits = new HashMap<>();
	/** table id → row id → column → tuple-0 values. */
	private final Map<Integer, Map<Integer, Map<Integer, Object[]>>> tables = new HashMap<>();
	private final Deque<Runnable> clientThreadQueue = new ArrayDeque<>();
	private final Map<Integer, ItemContainer> containers = new HashMap<>();
	private final Map<Skill, Integer> realLevels = new HashMap<>();
	private final Map<Integer, QuestState> questStates = new HashMap<>();
	/** enum id → key → int value. */
	private final Map<Integer, Map<Integer, Integer>> enums = new HashMap<>();
	private final EnumSet<WorldType> worldTypes = EnumSet.noneOf(WorldType.class);
	private GameState gameState = GameState.LOGIN_SCREEN;
	private int nextRowId = 1;
	private int lastScriptResult;
	private int scriptRuns;

	public FakeClient()
	{
		when(client.getVarpValue(anyInt())).thenAnswer(i -> varps.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.getVarbitValue(anyInt())).thenAnswer(i -> varbits.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.getGameState()).thenAnswer(i -> gameState);
		when(client.getDBRowsByValue(anyInt(), anyInt(), anyInt(), any()))
			.thenAnswer(i -> rowsByValue(i.getArgument(0), i.getArgument(1), i.getArgument(2), i.getArgument(3)));
		when(client.getDBTableField(anyInt(), anyInt(), anyInt()))
			.thenAnswer(i -> field(i.getArgument(0), i.getArgument(1), i.getArgument(2)));

		when(client.getDBTableRows(anyInt())).thenAnswer(i -> tableRows(i.getArgument(0)));
		when(client.getItemContainer(anyInt())).thenAnswer(i -> containers.get(i.<Integer>getArgument(0)));
		when(client.getRealSkillLevel(any(Skill.class))).thenAnswer(i -> realLevel(i.getArgument(0)));
		when(client.getWorldType()).thenAnswer(i -> EnumSet.copyOf(worldTypes));
		when(client.getEnum(anyInt())).thenAnswer(i -> enumComposition(i.getArgument(0)));
		// Quest#getState: runScript(QUEST_STATUS_GET, questId), then getIntStack()[0] (2 finished, 1 not started).
		doAnswer(i ->
		{
			scriptRuns++;
			if (!Objects.equals(i.getArgument(0), ScriptID.QUEST_STATUS_GET))
			{
				throw new UnsupportedOperationException("FakeClient runs QUEST_STATUS_GET only");
			}
			QuestState state = questStates.getOrDefault(i.<Integer>getArgument(1), QuestState.NOT_STARTED);
			lastScriptResult = state == QuestState.FINISHED ? 2 : state == QuestState.NOT_STARTED ? 1 : 0;
			return null;
		}).when(client).runScript(any(), any());
		when(client.getIntStack()).thenAnswer(i -> new int[]{lastScriptResult});

		doAnswer(i -> clientThreadQueue.add(i.getArgument(0))).when(clientThread).invokeLater(any(Runnable.class));
		doAnswer(i -> clientThreadQueue.add(i.getArgument(0))).when(clientThread).invoke(any(Runnable.class));
	}

	public Client client()
	{
		return client;
	}

	public ClientThread clientThread()
	{
		return clientThread;
	}

	/** The bus the fake posts its events on; bind it where the code under test injects an {@code EventBus}. */
	public EventBus eventBus()
	{
		return eventBus;
	}

	public void register(Object subscriber)
	{
		eventBus.register(subscriber);
	}

	public void post(Object event)
	{
		eventBus.post(event);
	}

	/** Runs queued client-thread work, including work queued while running, as one client cycle would. */
	public void runClientThread()
	{
		Runnable r;
		while ((r = clientThreadQueue.poll()) != null)
		{
			r.run();
		}
	}

	public int pendingClientThreadWork()
	{
		return clientThreadQueue.size();
	}

	/** Sets a varp and posts {@link VarbitChanged} as the client does, even when the value is unchanged. */
	public void setVarp(int varpId, int value)
	{
		varps.put(varpId, value);
		VarbitChanged e = new VarbitChanged();
		e.setVarpId(varpId);
		e.setVarbitId(-1);
		e.setValue(value);
		post(e);
	}

	public void setVarbit(int varbitId, int value)
	{
		varbits.put(varbitId, value);
		VarbitChanged e = new VarbitChanged();
		// The client reports a varbit change with its backing varp; tests key on the varbit id only.
		e.setVarpId(-1);
		e.setVarbitId(varbitId);
		e.setValue(value);
		post(e);
	}

	/** Sets values without posting events, e.g. vars that are already in place when the plugin starts. */
	public void setVarpQuietly(int varpId, int value)
	{
		varps.put(varpId, value);
	}

	public void setVarbitQuietly(int varbitId, int value)
	{
		varbits.put(varbitId, value);
	}

	/** Clears all vars without events, as on logout before another account logs in. */
	public void clearVars()
	{
		varps.clear();
		varbits.clear();
	}

	public void setGameState(GameState state)
	{
		gameState = state;
		GameStateChanged e = new GameStateChanged();
		e.setGameState(state);
		post(e);
	}

	public void setGameStateQuietly(GameState state)
	{
		gameState = state;
	}

	/** Posts one {@link GameTick}. */
	public void tick()
	{
		post(new GameTick());
	}

	/** Replaces a container's contents and posts {@link ItemContainerChanged}, as the client does. */
	public void setContainer(int containerId, Item... items)
	{
		setContainerQuietly(containerId, items);
		post(new ItemContainerChanged(containerId, containers.get(containerId)));
	}

	public void setContainerQuietly(int containerId, Item... items)
	{
		ItemContainer container = mock(ItemContainer.class);
		Item[] copy = items.clone();
		when(container.getId()).thenReturn(containerId);
		when(container.getItems()).thenReturn(copy);
		containers.put(containerId, container);
	}

	/** Forgets all containers without events, as the client does at logout. */
	public void clearContainers()
	{
		containers.clear();
	}

	/** Sets a real level and posts {@link StatChanged}. */
	public void setRealLevel(Skill skill, int level)
	{
		realLevels.put(skill, level);
		post(new StatChanged(skill, 0, level, level));
	}

	public void setRealLevelQuietly(Skill skill, int level)
	{
		realLevels.put(skill, level);
	}

	public void setQuestState(Quest quest, QuestState state)
	{
		questStates.put(quest.getId(), state);
	}

	/** How many client scripts ran (each quest state read runs one). */
	public int scriptRuns()
	{
		return scriptRuns;
	}

	public void setWorldTypes(WorldType... types)
	{
		worldTypes.clear();
		worldTypes.addAll(List.of(types));
	}

	public void setEnumValue(int enumId, int key, int value)
	{
		enums.computeIfAbsent(enumId, e -> new HashMap<>()).put(key, value);
	}

	/** Adds a DB row with a fixed id, for tables whose row ids our data refers to. */
	public void addDbRowWithId(int tableId, int rowId, Map<Integer, Object[]> columns)
	{
		tables.computeIfAbsent(tableId, t -> new HashMap<>()).put(rowId, new HashMap<>(columns));
	}

	/**
	 * Adds a DB row and returns its id.
	 *
	 * @param columns column id → tuple-0 values
	 */
	public int addDbRow(int tableId, Map<Integer, Object[]> columns)
	{
		int rowId = nextRowId++;
		tables.computeIfAbsent(tableId, t -> new HashMap<>()).put(rowId, new HashMap<>(columns));
		return rowId;
	}

	/**
	 * Fills the SlayerTask and SlayerTaskSublist tables the way the game links them: regular tasks by
	 * {@code COL_ID}, boss sub-tasks through a sublist row keyed by {@code COL_TASK_SUBTABLE_ID}.
	 */
	public void seedSlayerTables(GameData data)
	{
		for (SlayerTaskDef task : data.tasks())
		{
			TaskKey key = task.getKey();
			if (key.getBossSublistId().isPresent())
			{
				int taskRow = addDbRow(DBTableID.SlayerTask.ID,
					Map.of(DBTableID.SlayerTask.COL_NAME_UPPERCASE, new Object[]{task.getName()}));
				addDbRow(DBTableID.SlayerTaskSublist.ID, Map.of(
					DBTableID.SlayerTaskSublist.COL_TASK_SUBTABLE_ID, new Object[]{key.getBossSublistId().getAsInt()},
					DBTableID.SlayerTaskSublist.COL_TASK, new Object[]{taskRow}));
			}
			else
			{
				addSlayerTaskRow(key.getId(), task.getName());
			}
		}
	}

	public int addSlayerTaskRow(int taskId, String name)
	{
		return addDbRow(DBTableID.SlayerTask.ID, Map.of(
			DBTableID.SlayerTask.COL_ID, new Object[]{taskId},
			DBTableID.SlayerTask.COL_NAME_UPPERCASE, new Object[]{name}));
	}

	private int realLevel(Skill skill)
	{
		return realLevels.getOrDefault(skill, skill == Skill.HITPOINTS ? 10 : 1);
	}

	private EnumComposition enumComposition(int enumId)
	{
		Map<Integer, Integer> values = enums.getOrDefault(enumId, Collections.emptyMap());
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(anyInt())).thenAnswer(i -> values.getOrDefault(i.<Integer>getArgument(0), -1));
		return e;
	}

	private List<Integer> tableRows(int tableId)
	{
		List<Integer> rows = new ArrayList<>(tables.getOrDefault(tableId, Collections.emptyMap()).keySet());
		Collections.sort(rows);
		return rows;
	}

	private List<Integer> rowsByValue(int tableId, int column, int tuple, Object value)
	{
		if (tuple != 0)
		{
			throw new UnsupportedOperationException("FakeClient stores tuple 0 only");
		}
		List<Integer> rows = new ArrayList<>();
		tables.getOrDefault(tableId, Collections.emptyMap()).forEach((rowId, columns) ->
		{
			Object[] values = columns.get(column);
			if (values != null && values.length > 0 && Objects.equals(values[0], value))
			{
				rows.add(rowId);
			}
		});
		Collections.sort(rows);
		return rows;
	}

	private Object[] field(int rowId, int column, int tuple)
	{
		if (tuple != 0)
		{
			throw new UnsupportedOperationException("FakeClient stores tuple 0 only");
		}
		for (Map<Integer, Map<Integer, Object[]>> rows : tables.values())
		{
			Map<Integer, Object[]> columns = rows.get(rowId);
			if (columns != null)
			{
				return columns.getOrDefault(column, new Object[0]);
			}
		}
		throw new IllegalArgumentException("no DB row " + rowId);
	}
}
