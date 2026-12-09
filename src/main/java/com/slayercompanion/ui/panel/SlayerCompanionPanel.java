package com.slayercompanion.ui.panel;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceWarning;
import com.slayercompanion.advice.TaskAdvice;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.JCheckBox;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.PluginPanel;

/**
 * The side panel: one scrolling column of sections, each built from its part of a {@link PanelState}. States come
 * in from any thread through {@link #post}; only the newest one is applied, on the EDT.
 */
public class SlayerCompanionPanel extends PluginPanel
{
	private final ZoneId zone;
	private final AtomicReference<PanelState> pending = new AtomicReference<>();

	private final OverlayToggle overlayToggle = new OverlayToggle();
	private final MessageSection message = new MessageSection();
	private final NoticeSection notices = new NoticeSection();
	private final HeaderSection header = new HeaderSection();
	private final ThreatSection threat = new ThreatSection();
	private final WeaknessSection weakness = new WeaknessSection();
	private final GearSection gear;
	private final InventorySection inventory;
	private final LocationSection location = new LocationSection(this::onShowPath);
	private final TipsSection tips = new TipsSection();
	private final FooterSection footer = new FooterSection();

	private PanelState shown;
	private BiConsumer<TaskAdvice, String> showPathListener = (a, id) ->
	{
	};

	@Inject
	SlayerCompanionPanel(ItemIcons icons)
	{
		this(icons, ZoneId.systemDefault());
	}

	@VisibleForTesting
	public SlayerCompanionPanel(ItemIcons icons, ZoneId zone)
	{
		this.zone = zone;
		this.gear = new GearSection(icons);
		this.inventory = new InventorySection(icons);
		setLayout(new DynamicGridLayout(0, 1, 0, 0));
		add(overlayToggle);
		add(message);
		add(notices);
		add(header);
		add(threat);
		add(weakness);
		add(gear);
		add(inventory);
		add(location);
		add(tips);
		add(footer);
		update(PanelState.LOGGED_OUT);
	}

	/** Any thread. Bursts of states collapse into one EDT update with the newest. */
	public void post(PanelState state)
	{
		if (pending.getAndSet(state) == null)
		{
			SwingUtilities.invokeLater(this::applyPending);
		}
	}

	private void applyPending()
	{
		PanelState state = pending.getAndSet(null);
		if (state != null)
		{
			update(state);
		}
	}

	/** EDT only. */
	public void update(PanelState state)
	{
		PanelUi.assertEdt();
		if (state.equals(shown))
		{
			return;
		}
		shown = state;
		Optional<PanelModel.Message> msg = PanelModel.message(state);
		Optional<TaskAdvice> advice = msg.isPresent() ? Optional.empty() : state.getAdvice();
		// Unknown tasks and the generic boss task have a header and a notice, nothing to advise on.
		Optional<TaskAdvice> detail = advice.filter(a -> a.isKnownTask() && !a.hasWarning(AdviceWarning.Kind.NO_MONSTER));

		boolean changed = message.show(msg);
		ImmutableList<PanelModel.Notice> n = PanelModel.notices(state);
		changed |= notices.show(n.isEmpty() ? Optional.empty() : Optional.of(n));
		changed |= header.show(advice.map(TaskAdvice::getHeader));
		changed |= threat.show(detail.flatMap(TaskAdvice::getThreat));
		changed |= weakness.show(detail.flatMap(TaskAdvice::getWeakness));
		changed |= gear.show(detail.flatMap(a -> a.getGear().map(g -> new GearSection.Part(a.getHeader().getTask(), g))));
		changed |= inventory.show(detail.map(TaskAdvice::getInventory).filter(l -> !l.isEmpty()));
		changed |= location.show(detail.map(a -> new LocationSection.Part(a.getLocation(),
			ImmutableList.copyOf(a.getWarnings().stream().filter(w -> w.getKind() == AdviceWarning.Kind.NO_LOCATION)
				.collect(Collectors.toList())),
			state.isPathButton() ? Optional.of(a) : Optional.empty())));
		changed |= tips.show(detail.map(TaskAdvice::getTips).filter(l -> !l.isEmpty()));
		changed |= footer.show(Optional.of(PanelModel.footer(state, zone)));
		if (changed)
		{
			revalidate();
			repaint();
		}
	}

	/** Any thread: ticks or clears the "Show overlay" box to match the config. */
	public void setOverlayShown(boolean shown)
	{
		SwingUtilities.invokeLater(() -> overlayToggle.setShown(shown));
	}

	/**
	 * Any thread: called on the EDT with the shown advice and a location id when the player clicks "Show path" or a
	 * place's "Path here".
	 */
	public void setShowPathListener(BiConsumer<TaskAdvice, String> listener)
	{
		SwingUtilities.invokeLater(() -> showPathListener = listener);
	}

	private void onShowPath(TaskAdvice advice, String locationId)
	{
		showPathListener.accept(advice, locationId);
	}

	/** Any thread: called on the EDT with the new value when the player clicks "Show overlay". */
	public void setOverlayToggleListener(Consumer<Boolean> listener)
	{
		SwingUtilities.invokeLater(() -> overlayToggle.setListener(listener));
	}

	@VisibleForTesting
	LocationSection locationSection()
	{
		return location;
	}

	@VisibleForTesting
	JCheckBox overlayToggleBox()
	{
		return overlayToggle.box();
	}

	@VisibleForTesting
	public PanelState getShown()
	{
		return shown;
	}

	@VisibleForTesting
	GearSection gearSection()
	{
		return gear;
	}
}
