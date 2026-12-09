package com.slayercompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Singleton;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataLoader;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.FakeClient;
import com.slayercompanion.fixtures.FakeRsProfileConfig;
import com.slayercompanion.items.OwnedItemsTracker;
import com.slayercompanion.player.PlayerProfileReader;
import com.slayercompanion.task.SlayerTaskTracker;
import com.slayercompanion.ui.overlay.TaskOverlay;
import com.slayercompanion.ui.panel.ItemIcons;
import com.slayercompanion.ui.panel.PanelState;
import com.slayercompanion.ui.panel.SlayerCompanionPanel;
import com.slayercompanion.ui.panel.StubItemIcons;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.AsyncBufferedImage;
import org.junit.After;
import org.junit.Test;

/**
 * The whole plugin, wired by Guice as RuneLite would, on a {@link FakeClient}: real trackers, a real executor thread
 * and the panel on the EDT. Only the client, overlay manager and toolbar are fakes.
 */
public class PluginIntegrationTest
{
	private static final String EXECUTOR_THREAD = "slayer-briefing-test-executor";
	private static final int VANNAKA = 3;

	/** Records the thread every non-null advice arrives on. */
	@Singleton
	static class RecordingOverlay extends TaskOverlay
	{
		final List<String> adviceThreads = Collections.synchronizedList(new ArrayList<>());
		volatile TaskAdvice advice;
		volatile int nullCount;

		@Inject
		RecordingOverlay(SkillIconManager skillIcons)
		{
			super(skillIcons);
		}

		@Override
		public synchronized void setAdvice(@Nullable TaskAdvice advice)
		{
			if (advice != null)
			{
				adviceThreads.add(Thread.currentThread().getName());
			}
			else
			{
				nullCount++;
			}
			this.advice = advice;
			super.setAdvice(advice);
		}
	}

	private final GameData data = TestGameData.get();
	private final FakeClient fake = new FakeClient();
	private final FakeRsProfileConfig rsConfig = new FakeRsProfileConfig();
	private final ItemManager itemManager = mock(ItemManager.class);
	private final OverlayManager overlayManager = mock(OverlayManager.class);
	private final ClientToolbar toolbar = mock(ClientToolbar.class);
	private final SlayerCompanionConfig config = mock(SlayerCompanionConfig.class, CALLS_REAL_METHODS);
	private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(
		r -> new Thread(r, EXECUTOR_THREAD));
	private final GameDataProvider dataProvider = new GameDataProvider(new GameDataLoader(TestGameData.gson())
	{
		@Override
		public GameData load()
		{
			return data;
		}
	});
	private final Injector injector;
	private final SlayerCompanionPlugin plugin = new SlayerCompanionPlugin();
	private final RecordingOverlay overlay;

	public PluginIntegrationTest()
	{
		when(itemManager.canonicalize(anyInt())).thenAnswer(i -> i.getArgument(0));
		// Rune pictures for the overlay; never loaded here, as without a game cache.
		when(itemManager.getImage(anyInt())).thenAnswer(
			i -> new AsyncBufferedImage(fake.clientThread(), 36, 32, BufferedImage.TYPE_INT_ARGB));
		fake.seedSlayerTables(data);
		injector = Guice.createInjector(new AbstractModule()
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
				bind(TaskOverlay.class).to(RecordingOverlay.class);
				bind(ItemIcons.class).to(StubItemIcons.class);
			}
		});
		injector.injectMembers(plugin);
		overlay = (RecordingOverlay) injector.getInstance(TaskOverlay.class);
	}

	@After
	public void stopExecutor()
	{
		executor.shutdownNow();
	}

	// ---- helpers

	private void onEdt(Runnable r) throws Exception
	{
		SwingUtilities.invokeAndWait(r);
	}

	private void start() throws Exception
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
	}

	private void stop() throws Exception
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
		// Work handed to the client thread during shutDown (the Shortest Path bridge's stop) runs on its next turn.
		executor.submit(() ->
		{
		}).get(5, TimeUnit.SECONDS);
		fake.runClientThread();
	}

	/** One client cycle, then every computation it caused, then the EDT. */
	private void settle() throws Exception
	{
		fake.runClientThread();
		fake.tick();
		fake.runClientThread();
		// The executor is single-threaded and runs by trigger time: this runs after every debounced request so far.
		executor.schedule(() ->
		{
		}, AdviceUpdater.DEBOUNCE_MS * 2, TimeUnit.MILLISECONDS).get(5, TimeUnit.SECONDS);
		onEdt(() ->
		{
		});
	}

	private SlayerCompanionPanel panel()
	{
		org.mockito.ArgumentCaptor<NavigationButton> button = org.mockito.ArgumentCaptor.forClass(
			NavigationButton.class);
		verify(toolbar, org.mockito.Mockito.atLeastOnce()).addNavigation(button.capture());
		return (SlayerCompanionPanel) button.getValue().getPanel();
	}

	private PanelState shown() throws Exception
	{
		PanelState[] out = new PanelState[1];
		onEdt(() -> out[0] = panel().getShown());
		return out[0];
	}

	private void login(String profile) throws Exception
	{
		fake.setGameState(GameState.LOGGING_IN);
		rsConfig.switchProfile(fake, profile);
		for (Skill skill : Skill.values())
		{
			fake.setRealLevelQuietly(skill, 70);
		}
		fake.setGameState(GameState.LOGGED_IN);
		settle();
	}

	private void logout() throws Exception
	{
		fake.clearContainers();
		fake.setGameState(GameState.LOGIN_SCREEN);
		rsConfig.switchProfile(fake, null);
		settle();
	}

	private SlayerTaskDef taskDef(String name)
	{
		return data.tasks().stream().filter(t -> t.getName().equals(name)).findFirst().get();
	}

	private void assign(String name, int amount) throws Exception
	{
		SlayerTaskDef def = taskDef(name);
		fake.setVarbit(VarbitID.SLAYER_MASTER, VANNAKA);
		fake.setVarp(VarPlayerID.SLAYER_COUNT, amount);
		fake.setVarp(VarPlayerID.SLAYER_COUNT_ORIGINAL, amount);
		fake.setVarp(VarPlayerID.SLAYER_TARGET, def.getKey().getId());
		settle();
	}

	private void setCount(int count) throws Exception
	{
		fake.setVarp(VarPlayerID.SLAYER_COUNT, count);
		settle();
	}

	private void openBank() throws Exception
	{
		int whip = data.items().stream().filter(i -> i.getName().equals("Abyssal whip")).findFirst().get().getId();
		fake.setContainer(InventoryID.BANK, new Item(whip, 1));
		settle();
	}

	// ---- tests

	@Test
	public void realisticSessionPublishesTheRightAdviceOnTheRightThreads() throws Exception
	{
		start();
		settle();
		assertNull("logged out: no overlay", overlay.advice);
		assertEquals(PanelState.Status.LOGGED_OUT, shown().getStatus());
		verify(overlayManager).add(overlay);

		login("profile-a");
		assertNull(overlay.advice);
		assertEquals(PanelState.Status.NO_TASK, shown().getStatus());
		assertFalse("bank never scanned", shown().getBankScannedAt().isPresent());

		openBank();
		assertTrue("bank scanned", shown().getBankScannedAt().isPresent());

		assign("Hill Giants", 40);
		assertEquals("Hill Giants", overlay.advice.getHeader().getTaskName());
		assertEquals(40, overlay.advice.getHeader().getRemaining());
		assertEquals(PanelState.Status.READY, shown().getStatus());
		assertEquals(40, shown().getAdvice().get().getHeader().getRemaining());
		assertTrue("the whip from the bank is used", overlay.advice.getGear().get().getResult().getBest().isPresent());

		setCount(39);
		setCount(38);
		assertEquals(38, overlay.advice.getHeader().getRemaining());
		assertEquals(38, shown().getAdvice().get().getHeader().getRemaining());

		setCount(0);
		assertNull("task complete: overlay hidden", overlay.advice);
		assertEquals(PanelState.Status.NO_TASK, shown().getStatus());

		logout();
		assertNull(overlay.advice);
		assertEquals(PanelState.Status.LOGGED_OUT, shown().getStatus());

		assertFalse(overlay.adviceThreads.isEmpty());
		assertTrue("advice computed and applied on the executor, never the client thread or EDT: "
			+ overlay.adviceThreads, overlay.adviceThreads.stream().allMatch(EXECUTOR_THREAD::equals));
		stop();
	}

	@Test
	public void accountSwitchDoesNotCarryTheTaskOrBank() throws Exception
	{
		start();
		login("profile-a");
		openBank();
		assign("Hill Giants", 40);
		assertEquals(PanelState.Status.READY, shown().getStatus());
		logout();
		fake.clearVars();
		login("profile-b");
		assertNull(overlay.advice);
		assertEquals(PanelState.Status.NO_TASK, shown().getStatus());
		assertFalse("the other account's bank is not shown", shown().getBankScannedAt().isPresent());
		stop();
	}

	@Test
	public void unknownTaskShowsItsNameWithoutCrashing() throws Exception
	{
		start();
		login("profile-a");
		fake.addSlayerTaskRow(4321, "Mystery beasts");
		fake.setVarp(VarPlayerID.SLAYER_COUNT, 10);
		fake.setVarp(VarPlayerID.SLAYER_TARGET, 4321);
		settle();
		assertEquals(PanelState.Status.READY, shown().getStatus());
		assertFalse(shown().getAdvice().get().isKnownTask());
		stop();
	}

	@Test
	public void overlaySwitchAddsAndRemovesIt() throws Exception
	{
		start();
		when(config.showOverlay()).thenReturn(false);
		plugin.onConfigChanged(configChanged());
		verify(overlayManager).remove(overlay);
		when(config.showOverlay()).thenReturn(true);
		plugin.onConfigChanged(configChanged());
		verify(overlayManager, times(2)).add(overlay);
		stop();
		verify(overlayManager, times(2)).remove(overlay);
	}

	@Test
	public void overlayOffAtStartIsNeverAddedNorRemoved() throws Exception
	{
		when(config.showOverlay()).thenReturn(false);
		start();
		stop();
		verify(overlayManager, never()).add(any());
		verify(overlayManager, never()).remove(any());
	}

	@Test
	public void togglingTwentyTimesLeaksNothing() throws Exception
	{
		SlayerTaskTracker tasks = injector.getInstance(SlayerTaskTracker.class);
		OwnedItemsTracker items = injector.getInstance(OwnedItemsTracker.class);
		PlayerProfileReader profile = injector.getInstance(PlayerProfileReader.class);
		start();
		login("profile-a");
		assign("Hill Giants", 40);
		stop();
		for (int i = 0; i < 19; i++)
		{
			start();
			settle();
			assertEquals("advice comes back after a restart", 40, overlay.advice.getHeader().getRemaining());
			stop();
		}
		verify(overlayManager, times(20)).add(overlay);
		verify(overlayManager, times(20)).remove(overlay);
		verify(toolbar, times(20)).addNavigation(any());
		verify(toolbar, times(20)).removeNavigation(any());
		assertEquals(0, tasks.listenerCount());
		assertEquals(0, items.listenerCount());
		assertEquals(0, profile.listenerCount());
		assertNull("nothing shown after shutDown", overlay.advice);
		assertFalse("the Shortest Path bridge stops listening", injector.getInstance(ShortestPathBridge.class)
			.isRegistered());
		assertFalse(overlay.lines().isPresent());

		// Stopped: game events reach nobody, so no client-thread reads and no computation.
		int threadsBefore = overlay.adviceThreads.size();
		fake.setVarp(VarPlayerID.SLAYER_COUNT, 39);
		assertEquals(0, fake.pendingClientThreadWork());
		settle();
		assertEquals(threadsBefore, overlay.adviceThreads.size());

		start();
		settle();
		assertEquals(1, tasks.listenerCount());
		assertEquals(1, items.listenerCount());
		assertEquals(1, profile.listenerCount());
		assertEquals("state read fresh on start while logged in", 39, overlay.advice.getHeader().getRemaining());
		stop();
	}

	private static net.runelite.client.events.ConfigChanged configChanged()
	{
		net.runelite.client.events.ConfigChanged e = new net.runelite.client.events.ConfigChanged();
		e.setGroup(SlayerCompanionConfig.GROUP);
		e.setKey("showOverlay");
		return e;
	}
}
