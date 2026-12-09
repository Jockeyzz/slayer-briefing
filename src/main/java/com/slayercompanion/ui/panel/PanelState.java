package com.slayercompanion.ui.panel;

import com.slayercompanion.advice.TaskAdvice;
import java.time.Instant;
import java.util.Optional;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/** Everything the side panel shows, as one immutable value; built off the EDT and handed to the panel whole. */
@Value
@Builder(toBuilder = true)
public class PanelState
{
	public enum Status
	{
		/** On the login screen or logging in. */
		LOGGED_OUT,
		/** Logged in without a slayer task. */
		NO_TASK,
		/** Advice is being worked out; {@code advice} holds the previous result for the same task, if any. */
		COMPUTING,
		/** {@code advice} is current. */
		READY,
		/** The bundled data failed to load: no advice at all. */
		DATA_FAILED,
		/** Working out this task's advice failed. */
		UNAVAILABLE,
	}

	public static final PanelState LOGGED_OUT = PanelState.builder().status(Status.LOGGED_OUT).build();

	@NonNull
	Status status;

	@NonNull
	@Builder.Default
	Optional<TaskAdvice> advice = Optional.empty();

	/** When the bank was last captured; empty when it never was in this RuneScape profile. */
	@NonNull
	@Builder.Default
	Optional<Instant> bankScannedAt = Optional.empty();

	/** The bank snapshot is older than {@link PanelModel#BANK_OLD_AFTER}: gear advice may miss newer items. */
	boolean bankOld;

	/** The "Shortest Path button" option: show "Show path" when the advice has targets. */
	boolean pathButton;

	/** Short description of the bundled data, e.g. "cache 2026-12-01-rev243"; empty when not loaded. */
	@NonNull
	@Builder.Default
	Optional<String> dataVersion = Optional.empty();
}
