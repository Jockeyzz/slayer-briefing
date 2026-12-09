package com.slayercompanion;

import com.google.inject.Provides;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.items.BankStore;
import com.slayercompanion.items.OwnedItemsTracker;
import com.slayercompanion.player.PlayerProfileReader;
import com.slayercompanion.task.SlayerTaskTracker;
import com.slayercompanion.task.TaskState;
import com.slayercompanion.ui.overlay.OverlayLine;
import com.slayercompanion.ui.overlay.TaskOverlay;
import com.slayercompanion.ui.panel.PanelModel;
import com.slayercompanion.ui.panel.PanelState;
import com.slayercompanion.ui.panel.SlayerCompanionPanel;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.inject.Provider;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;

/**
 * Wires the trackers (client thread) to the advice updater (executor) and its two views: the overlay reads a
 * volatile advice, the panel is updated on the EDT. Everything added in {@link #startUp} is removed in
 * {@link #shutDown}, so the plugin can be toggled any number of times, logged in or out.
 */
@Slf4j
@PluginDescriptor(
	name = "Slayer Briefing",
	description = "Where and how to do your current slayer task, with gear advice from items you own",
	tags = {"slayer", "slayer task", "task", "gear", "loadout", "dps", "location", "teleport", "weakness", "monster",
		"ironman"}
)
public class SlayerCompanionPlugin extends Plugin
{
	@Inject
	private EventBus eventBus;
	@Inject
	private OverlayManager overlayManager;
	@Inject
	private ScheduledExecutorService executor;
	@Inject
	private GameDataProvider dataProvider;
	@Inject
	private SlayerTaskTracker taskTracker;
	@Inject
	private OwnedItemsTracker itemsTracker;
	@Inject
	private PlayerProfileReader profileReader;
	@Inject
	private SlayerCompanionConfig config;
	@Inject
	private AdviceUpdater adviceUpdater;
	@Inject
	private TaskOverlay taskOverlay;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private ItemManager itemManager;
	@Inject
	private SpriteManager spriteManager;
	@Inject
	private ConfigManager configManager;
	@Inject
	private ClientThread clientThread;
	@Inject
	private ShortestPathBridge shortestPath;
	@Inject
	private Provider<SlayerCompanionPanel> panelProvider;

	private volatile SlayerCompanionPanel panel;
	private NavigationButton navButton;
	private boolean overlayAdded;

	@Override
	protected void startUp()
	{
		eventBus.register(taskTracker);
		eventBus.register(itemsTracker);
		eventBus.register(profileReader);
		taskOverlay.setVisibleLines(visibleLines(config));
		taskOverlay.loadGameIcons(itemManager, spriteManager);
		applyOverlayShown();
		// startUp runs on the EDT (PluginManager asserts it), so the panel is built there.
		panel = panelProvider.get();
		panel.setOverlayShown(config.showOverlay());
		panel.setShowPathListener(shortestPath::showPath);
		panel.setOverlayToggleListener(
			shown -> configManager.setConfiguration(SlayerCompanionConfig.GROUP, SlayerCompanionConfig.SHOW_OVERLAY, shown));
		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "panel_icon.png");
		navButton = NavigationButton.builder().tooltip("Slayer Briefing").icon(icon).priority(6).panel(panel).build();
		clientToolbar.addNavigation(navButton);
		shortestPath.start();
		adviceUpdater.start(this::publish);
		// Data is loaded once per client session; a restart of the plugin reuses it.
		dataProvider.loadAsync(executor, this::onDataLoaded, adviceUpdater::requestUpdate);
		requestRefresh();
		log.debug("Slayer Briefing started");
	}

	@Override
	protected void shutDown()
	{
		adviceUpdater.stop();
		shortestPath.stop();
		if (overlayAdded)
		{
			overlayManager.remove(taskOverlay);
			overlayAdded = false;
		}
		taskOverlay.setAdvice(null);
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		panel = null;
		eventBus.unregister(taskTracker);
		eventBus.unregister(itemsTracker);
		eventBus.unregister(profileReader);
		// The trackers' state belongs to the client thread; reset it there, after any work already queued.
		clientThread.invoke(() ->
		{
			taskTracker.reset();
			itemsTracker.reset();
			profileReader.reset();
		});
		log.debug("Slayer Briefing stopped");
	}

	private void onDataLoaded()
	{
		requestRefresh();
		adviceUpdater.requestUpdate();
	}

	/** Executor thread (or the EDT from {@code shutDown}). */
	private void publish(AdviceUpdate update)
	{
		taskOverlay.setAdvice(update.getAdvice().orElse(null));
		shortestPath.onAdvice(update, taskTracker.getState().getStatus(), config.shortestPathAuto());
		SlayerCompanionPanel p = panel;
		if (p != null)
		{
			p.post(panelState(update, taskTracker.getState().getStatus(),
				itemsTracker.getOwnedItems().getBankCapturedAt(),
				dataProvider.get().map(d -> PanelModel.dataVersion(d.getVersion())), Instant.now()).toBuilder()
				.pathButton(config.shortestPath()).build());
		}
	}

	static PanelState panelState(AdviceUpdate update, TaskState.Status task, Optional<Instant> bankScannedAt,
		Optional<String> dataVersion, Instant now)
	{
		PanelState.Status status;
		switch (update.getStatus())
		{
			case READY:
				status = PanelState.Status.READY;
				break;
			case COMPUTING:
				status = PanelState.Status.COMPUTING;
				break;
			case DATA_FAILED:
				status = PanelState.Status.DATA_FAILED;
				break;
			case FAILED:
				status = PanelState.Status.UNAVAILABLE;
				break;
			default:
				status = task == TaskState.Status.LOGGED_OUT ? PanelState.Status.LOGGED_OUT
					: task == TaskState.Status.NO_TASK ? PanelState.Status.NO_TASK
					// An active task the updater has not seen yet: its update follows within the debounce.
					: PanelState.Status.COMPUTING;
				break;
		}
		return PanelState.builder()
			.status(status)
			.advice(update.getAdvice())
			.bankScannedAt(bankScannedAt)
			.bankOld(PanelModel.isBankOld(bankScannedAt, now))
			.dataVersion(dataVersion)
			.build();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		// RS-profile keys (the saved bank, written every tick the bank changes) are data, not settings.
		if (!SlayerCompanionConfig.GROUP.equals(event.getGroup()) || BankStore.KEY.equals(event.getKey()))
		{
			return;
		}
		taskOverlay.setVisibleLines(visibleLines(config));
		applyOverlayShown();
		SlayerCompanionPanel p = panel;
		if (p != null)
		{
			p.setOverlayShown(config.showOverlay());
		}
		adviceUpdater.requestUpdate();
	}

	private void applyOverlayShown()
	{
		boolean show = config.showOverlay();
		if (show && !overlayAdded)
		{
			overlayManager.add(taskOverlay);
		}
		else if (!show && overlayAdded)
		{
			overlayManager.remove(taskOverlay);
		}
		overlayAdded = show;
	}

	static Set<OverlayLine.Kind> visibleLines(SlayerCompanionConfig config)
	{
		Set<OverlayLine.Kind> visible = EnumSet.noneOf(OverlayLine.Kind.class);
		if (config.overlayLocation())
		{
			visible.add(OverlayLine.Kind.LOCATION);
		}
		if (config.overlayRoute())
		{
			visible.add(OverlayLine.Kind.ROUTE);
		}
		if (config.overlayAttacks())
		{
			visible.add(OverlayLine.Kind.ATTACKS);
		}
		if (config.overlayWeakness())
		{
			visible.add(OverlayLine.Kind.WEAKNESS);
		}
		if (config.overlayWeapon())
		{
			visible.add(OverlayLine.Kind.WEAPON);
		}
		return visible;
	}

	private void requestRefresh()
	{
		taskTracker.requestRefresh();
		itemsTracker.requestRefresh();
		profileReader.requestRefresh();
	}

	@Provides
	SlayerCompanionConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SlayerCompanionConfig.class);
	}
}
