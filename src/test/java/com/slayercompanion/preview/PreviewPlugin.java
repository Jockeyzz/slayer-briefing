package com.slayercompanion.preview;

import com.slayercompanion.SlayerCompanionPlugin;
import com.slayercompanion.ui.overlay.OverlayLine;
import com.slayercompanion.ui.overlay.TaskOverlay;
import com.slayercompanion.ui.panel.ItemManagerIcons;
import com.slayercompanion.ui.panel.PanelState;
import com.slayercompanion.ui.panel.PanelStates;
import com.slayercompanion.ui.panel.SlayerCompanionPanel;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;

/**
 * Test-only plugin: shows fixture advice in the real panel (and overlay) so both can be looked at in the dev client
 * without logging in. Choose the state with system properties, see {@link PreviewLauncher}.
 */
@Slf4j
@PluginDescriptor(name = "Slayer Briefing Preview", description = "Fixture advice for checking the UI", developerPlugin = true)
public class PreviewPlugin extends Plugin
{
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private OverlayManager overlayManager;
	@Inject
	private ScheduledExecutorService executor;
	@Inject
	private ItemManagerIcons icons;

	private SlayerCompanionPanel panel;
	private NavigationButton navButton;
	private TaskOverlay overlay;

	@Override
	protected void startUp()
	{
		panel = new SlayerCompanionPanel(icons, ZoneId.systemDefault());
		navButton = NavigationButton.builder().tooltip("Slayer Briefing (preview)")
			.icon(ImageUtil.loadImageResource(SlayerCompanionPlugin.class, "panel_icon.png"))
			.priority(6).panel(panel).build();
		clientToolbar.addNavigation(navButton);
		overlay = new TaskOverlay(new SkillIconManager());
		overlay.setVisibleLines(EnumSet.allOf(OverlayLine.Kind.class));
		overlayManager.add(overlay);
		// Advice takes a moment to build; keep it off the EDT like the real plugin does.
		executor.execute(() ->
		{
			PanelState state = PreviewLauncher.selectedState();
			log.info("preview state: {}", state.getStatus());
			state.getAdvice().ifPresent(overlay::setAdvice);
			panel.post(state);
			// Open the panel straight away: the preview exists to look at it.
			SwingUtilities.invokeLater(() -> clientToolbar.openPanel(navButton));
		});
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(overlay);
	}

	/** Names of the selectable states (the snapshot states), for the error message. */
	static String states()
	{
		return String.join(", ", PanelStates.all().stream().map(PanelStates.Named::getName)
			.toArray(String[]::new));
	}
}
