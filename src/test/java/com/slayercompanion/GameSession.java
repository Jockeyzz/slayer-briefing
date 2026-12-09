package com.slayercompanion;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataLoader;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.FakeClient;
import com.slayercompanion.fixtures.FakeRsProfileConfig;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.ProfileSeeder;
import com.slayercompanion.ui.overlay.OverlayLine;
import com.slayercompanion.ui.overlay.TaskOverlay;
import com.slayercompanion.ui.panel.ItemIcons;
import com.slayercompanion.ui.panel.PanelState;
import com.slayercompanion.ui.panel.PanelTestSupport;
import com.slayercompanion.ui.panel.SlayerCompanionPanel;
import com.slayercompanion.ui.panel.StubItemIcons;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.AsyncBufferedImage;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/**
 * The whole plugin wired by Guice on a {@link FakeClient}, driven like a player's session: log in as an archetype,
 * open the bank, get a task, kill, change config, log out. Each action lets the client thread, the optimiser
 * executor and the EDT settle, so assertions read what the player would see next.
 */
public final class GameSession implements AutoCloseable
{
	private static final int[] RUNE_POUCH_TYPES = {
		VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_TYPE_2, VarbitID.RUNE_POUCH_TYPE_3,
		VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_TYPE_6,
	};
	private static final int[] RUNE_POUCH_QUANTITIES = {
		VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_QUANTITY_2, VarbitID.RUNE_POUCH_QUANTITY_3,
		VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_QUANTITY_6,
	};

	private final GameData data = TestGameData.get();
	private final FakeClient fake = new FakeClient();
	private final FakeRsProfileConfig rsConfig = new FakeRsProfileConfig();
	private final ItemManager itemManager = mock(ItemManager.class);
	private final OverlayManager overlayManager = mock(OverlayManager.class);
	private final ClientToolbar toolbar = mock(ClientToolbar.class);
	private final SlayerCompanionConfig config = mock(SlayerCompanionConfig.class, CALLS_REAL_METHODS);
	private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(
		r -> new Thread(r, "slayer-briefing-scenario"));
	private final SlayerCompanionPlugin plugin = new SlayerCompanionPlugin();
	private final TaskOverlay overlay;
	private Archetype player;

	public GameSession()
	{
		when(itemManager.canonicalize(anyInt())).thenAnswer(i -> i.getArgument(0));
		when(itemManager.getImage(anyInt())).thenAnswer(
			i -> new AsyncBufferedImage(fake.clientThread(), 36, 32, BufferedImage.TYPE_INT_ARGB));
		fake.seedSlayerTables(data);
		GameDataProvider dataProvider = new GameDataProvider(new GameDataLoader(TestGameData.gson())
		{
			@Override
			public GameData load()
			{
				return data;
			}
		});
		Injector injector = Guice.createInjector(new AbstractModule()
		{
			@Override
			protected void configure()
			{
				bind(Client.class).toInstance(fake.client());
				bind(ClientThread.class).toInstance(fake.clientThread());
				bind(EventBus.class).toInstance(fake.eventBus());
				bind(ItemManager.class).toInstance(itemManager);
				bind(SpriteManager.class).toInstance(mock(SpriteManager.class));
				bind(ConfigManager.class).toInstance(rsConfig.configManager());
				bind(OverlayManager.class).toInstance(overlayManager);
				bind(ClientToolbar.class).toInstance(toolbar);
				bind(ScheduledExecutorService.class).toInstance(executor);
				bind(GameDataProvider.class).toInstance(dataProvider);
				bind(SlayerCompanionConfig.class).toInstance(config);
				bind(ItemIcons.class).to(StubItemIcons.class);
			}
		});
		injector.injectMembers(plugin);
		overlay = injector.getInstance(TaskOverlay.class);
	}

	public GameData data()
	{
		return data;
	}

	// ---- plugin lifecycle

	public GameSession start() throws Exception
	{
		onEdt(() ->
		{
			try
			{
				plugin.startUp();
			}
			catch (Exception e)
			{
				throw new IllegalStateException(e);
			}
		});
		settle();
		return this;
	}

	public void stop() throws Exception
	{
		onEdt(() ->
		{
			try
			{
				plugin.shutDown();
			}
			catch (Exception e)
			{
				throw new IllegalStateException(e);
			}
		});
		executor.submit(() ->
		{
		}).get(5, TimeUnit.SECONDS);
		fake.runClientThread();
	}

	@Override
	public void close()
	{
		executor.shutdownNow();
	}

	// ---- the player's actions

	/**
	 * Logs in as the archetype: its levels, quests, diaries, unlocks, account type and world, with its inventory,
	 * worn items and rune pouch in place. The bank is not open; {@link #openBank()} shows it.
	 */
	public GameSession login(Archetype who, String rsProfile) throws Exception
	{
		player = who;
		fake.setGameState(GameState.LOGGING_IN);
		// Vars are the account's: whatever the last account left is gone; the seed below sets this one's.
		fake.clearVars();
		rsConfig.switchProfile(fake, rsProfile);
		ProfileSeeder.seed(fake, who.getProfile());
		OwnedItems items = who.getItems();
		fake.setContainerQuietly(InventoryID.INV, items(items, ItemStorage.INVENTORY));
		fake.setContainerQuietly(InventoryID.WORN, items(items, ItemStorage.WORN));
		int slot = 0;
		for (Map.Entry<Integer, Integer> rune : items.contents(ItemStorage.RUNE_POUCH).entrySet())
		{
			fake.setEnumValue(EnumID.RUNEPOUCH_RUNE, slot + 1, rune.getKey());
			fake.setVarbitQuietly(RUNE_POUCH_TYPES[slot], slot + 1);
			fake.setVarbitQuietly(RUNE_POUCH_QUANTITIES[slot], rune.getValue());
			slot++;
		}
		fake.setGameState(GameState.LOGGED_IN);
		settle();
		return this;
	}

	public GameSession openBank() throws Exception
	{
		fake.setContainer(InventoryID.BANK, items(player.getItems(), ItemStorage.BANK));
		settle();
		return this;
	}

	/** The bank as the player sees it after depositing or withdrawing: replaces its contents. */
	public GameSession openBank(Item... contents) throws Exception
	{
		fake.setContainer(InventoryID.BANK, contents);
		settle();
		return this;
	}

	public GameSession inventory(Item... contents) throws Exception
	{
		fake.setContainer(InventoryID.INV, contents);
		settle();
		return this;
	}

	public GameSession assign(String taskName, int amount, int masterGameId) throws Exception
	{
		SlayerTaskDef def = task(taskName);
		fake.setVarbit(VarbitID.SLAYER_MASTER, masterGameId);
		fake.setVarp(VarPlayerID.SLAYER_COUNT_ORIGINAL, amount);
		fake.setVarp(VarPlayerID.SLAYER_COUNT, amount);
		fake.setVarp(VarPlayerID.SLAYER_TARGET, def.getKey().getId());
		def.getKey().getBossSublistId().ifPresent(b -> fake.setVarbit(VarbitID.SLAYER_TARGET_BOSSID, b));
		settle();
		return this;
	}

	/** A Konar task: the area varp is set before the target, as one assignment. */
	public GameSession assignKonar(String taskName, int amount, int areaId) throws Exception
	{
		fake.setVarp(VarPlayerID.SLAYER_AREA, areaId);
		return assign(taskName, amount, Masters.KONAR);
	}

	public GameSession kill(int count) throws Exception
	{
		for (int i = 0; i < count; i++)
		{
			fake.setVarp(VarPlayerID.SLAYER_COUNT, fake.client().getVarpValue(VarPlayerID.SLAYER_COUNT) - 1);
			fake.tick();
		}
		settle();
		return this;
	}

	public GameSession finishTask() throws Exception
	{
		fake.setVarp(VarPlayerID.SLAYER_COUNT, 0);
		fake.setVarp(VarPlayerID.SLAYER_AREA, 0);
		settle();
		return this;
	}

	public GameSession hop() throws Exception
	{
		fake.setGameState(GameState.HOPPING);
		fake.setGameState(GameState.LOADING);
		fake.setGameState(GameState.LOGGED_IN);
		settle();
		return this;
	}

	public GameSession logout() throws Exception
	{
		fake.clearContainers();
		fake.setGameState(GameState.LOGIN_SCREEN);
		rsConfig.switchProfile(fake, null);
		settle();
		return this;
	}

	/**
	 * Changes config items the way the config panel does: new values, then a {@link ConfigChanged}. Stub with
	 * {@code when(c.item()).thenReturn(value)}.
	 */
	public GameSession configure(Consumer<SlayerCompanionConfig> stubbing) throws Exception
	{
		stubbing.accept(config);
		return reconfigured();
	}

	public SlayerCompanionConfig config()
	{
		return config;
	}

	/** After stubbing {@link #config()} directly: tells the plugin, as RuneLite's config manager does. */
	public GameSession reconfigured() throws Exception
	{
		ConfigChanged e = new ConfigChanged();
		e.setGroup(SlayerCompanionConfig.GROUP);
		e.setKey("scenario");
		onEdt(() -> plugin.onConfigChanged(e));
		settle();
		return this;
	}

	// ---- what the player sees

	public Optional<TaskAdvice> advice() throws Exception
	{
		return shown().getAdvice();
	}

	public PanelState shown() throws Exception
	{
		AtomicReference<PanelState> out = new AtomicReference<>();
		onEdt(() -> out.set(panel().getShown()));
		return out.get();
	}

	/** Overlay lines as "label: text | right", empty when the overlay shows nothing. */
	public List<String> overlayLines()
	{
		return overlay.lines().map(lines -> lines.stream().map(GameSession::describe).collect(Collectors.toList()))
			.orElseGet(ArrayList::new);
	}

	public Optional<OverlayLine> overlayLine(OverlayLine.Kind kind)
	{
		return overlay.lines().flatMap(lines -> lines.stream().filter(l -> l.getKind() == kind).findFirst());
	}

	/** Every visible label of the side panel, in order. */
	public String panelText() throws Exception
	{
		AtomicReference<String> out = new AtomicReference<>();
		onEdt(() -> out.set(PanelTestSupport.text(panel())));
		return out.get();
	}

	/** Whether the overlay is currently registered with the overlay manager (the "Show overlay" switch). */
	public boolean overlayRegistered()
	{
		int net = 0;
		for (org.mockito.invocation.Invocation i : Mockito.mockingDetails(overlayManager).getInvocations())
		{
			String name = i.getMethod().getName();
			net += name.equals("add") ? 1 : name.equals("remove") ? -1 : 0;
		}
		return net > 0;
	}

	// ---- plumbing

	/** One client cycle, every computation it caused, then the EDT. */
	public void settle() throws Exception
	{
		fake.runClientThread();
		fake.tick();
		fake.runClientThread();
		executor.schedule(() ->
		{
		}, AdviceUpdater.DEBOUNCE_MS * 2, TimeUnit.MILLISECONDS).get(30, TimeUnit.SECONDS);
		onEdt(() ->
		{
		});
	}

	private SlayerCompanionPanel panel()
	{
		ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(toolbar, Mockito.atLeastOnce()).addNavigation(button.capture());
		return (SlayerCompanionPanel) button.getValue().getPanel();
	}

	public SlayerTaskDef task(String name)
	{
		return data.tasks().stream().filter(t -> t.getName().equals(name)).findFirst()
			.orElseThrow(() -> new IllegalArgumentException("no task " + name));
	}

	private static Item[] items(OwnedItems items, ItemStorage storage)
	{
		return items.contents(storage).entrySet().stream().map(e -> new Item(e.getKey(), e.getValue()))
			.toArray(Item[]::new);
	}

	private static String describe(OverlayLine l)
	{
		String s = l.getLabel().isEmpty() ? l.getText() : l.getLabel() + ": " + l.getText();
		return l.getRight().isEmpty() ? s : s + " | " + l.getRight();
	}

	private static void onEdt(Runnable r) throws Exception
	{
		SwingUtilities.invokeAndWait(r);
	}

	/** {@code SLAYER_MASTER} values. */
	public static final class Masters
	{
		public static final int TURAEL = 1;
		public static final int MAZCHNA = 2;
		public static final int VANNAKA = 3;
		public static final int CHAELDAR = 4;
		public static final int DURADEL = 5;
		public static final int NIEVE = 6;
		public static final int KRYSTILIA = 7;
		public static final int KONAR = 8;

		private Masters()
		{
		}
	}
}
