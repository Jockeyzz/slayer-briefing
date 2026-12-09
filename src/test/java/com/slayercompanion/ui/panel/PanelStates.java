package com.slayercompanion.ui.panel;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.AdviceWarning;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.ui.overlay.OverlayStates;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Optional;
import lombok.Value;

/** Named panel states for snapshots, tests and the preview launcher: the overlay's states plus panel-only ones. */
public final class PanelStates
{
	/** Fixed so snapshots do not change from run to run. */
	public static final ZoneId ZONE = ZoneOffset.UTC;
	public static final Instant BANK_SCANNED = Instant.parse("2026-12-08T14:03:00Z");

	@Value
	public static class Named
	{
		String name;
		String caption;
		PanelState state;
	}

	private PanelStates()
	{
	}

	public static ImmutableList<Named> all()
	{
		GameData data = TestGameData.get();
		String version = PanelModel.dataVersion(data.getVersion());
		ImmutableList.Builder<Named> out = ImmutableList.builder();
		out.add(new Named("logged-out", "logged out", PanelState.builder().status(PanelState.Status.LOGGED_OUT)
			.dataVersion(Optional.of(version)).build()));
		out.add(new Named("no-task", "no task", PanelState.builder().status(PanelState.Status.NO_TASK)
			.bankScannedAt(Optional.of(BANK_SCANNED)).dataVersion(Optional.of(version)).build()));
		out.add(new Named("no-task-no-bank", "no task, bank never scanned", PanelState.builder()
			.status(PanelState.Status.NO_TASK).dataVersion(Optional.of(version)).build()));
		out.add(new Named("computing", "computing (first result)", PanelState.builder()
			.status(PanelState.Status.COMPUTING).bankScannedAt(Optional.of(BANK_SCANNED))
			.dataVersion(Optional.of(version)).build()));
		out.add(new Named("data-failed", "bundled data failed to load", PanelState.builder()
			.status(PanelState.Status.DATA_FAILED).bankScannedAt(Optional.of(BANK_SCANNED)).build()));
		out.add(new Named("unavailable", "advice failed for this task", PanelState.builder()
			.status(PanelState.Status.UNAVAILABLE).bankScannedAt(Optional.of(BANK_SCANNED))
			.dataVersion(Optional.of(version)).build()));
		for (OverlayStates.State s : OverlayStates.all())
		{
			out.add(new Named(s.getName(), s.getCaption(), ready(s.getAdvice(), version)));
		}
		out.add(new Named("bank-old", "bank snapshot older than two weeks", ready(OverlayStates.all().get(0)
			.getAdvice(), version).toBuilder().bankOld(true).build()));
		out.add(new Named("longest-name", "longest task name, maxed-main", ready(longestName(data), version)));
		return out.build();
	}

	public static Optional<Named> byName(String name)
	{
		return all().stream().filter(n -> n.getName().equals(name)).findFirst();
	}

	static PanelState ready(TaskAdvice advice, String version)
	{
		boolean bank = !advice.hasWarning(AdviceWarning.Kind.BANK_NEVER_SCANNED);
		return PanelState.builder().status(PanelState.Status.READY).advice(Optional.of(advice))
			.bankScannedAt(bank ? Optional.of(BANK_SCANNED) : Optional.empty()).dataVersion(Optional.of(version))
			// The "Shortest Path button" option defaults on.
			.pathButton(true).build();
	}

	private static TaskAdvice longestName(GameData data)
	{
		SlayerTaskDef def = AdviceFixtures.holdableTasks(data).stream()
			.max(Comparator.comparingInt((SlayerTaskDef t) -> t.getName().length()).thenComparing(SlayerTaskDef::getName))
			.orElseThrow(IllegalStateException::new);
		return OverlayStates.build(new AdviceService(data), data, def.getName(), 1204, Archetypes.maxedMain(),
			Archetypes.maxedMain().getItems());
	}

	/** A READY state for any task and archetype, as the preview launcher selects them. */
	public static PanelState forTask(String archetype, String taskName, int remaining)
	{
		GameData data = TestGameData.get();
		return ready(OverlayStates.build(new AdviceService(data), data, taskName, remaining,
			Archetypes.load(archetype), Archetypes.load(archetype).getItems()), PanelModel.dataVersion(data.getVersion()));
	}
}
