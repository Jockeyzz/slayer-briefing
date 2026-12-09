package com.slayercompanion.ui.panel;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceWarning;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.advice.TaskItemStatus;
import com.slayercompanion.data.DataVersion;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.Value;

/** The panel's wording, decided without Swing so it can be tested directly. */
public final class PanelModel
{
	static final String BANK_PROMPT_TITLE = "Open your bank once";
	/** A plugin heuristic, not a game fact: long enough that a weekly player is not nagged. */
	public static final Duration BANK_OLD_AFTER = Duration.ofDays(14);
	static final String BANK_OLD_TITLE = "Bank last seen a while ago";
	static final String BANK_OLD_TEXT = "Open your bank so gear advice counts items you got since.";
	static final String BANK_PROMPT_TEXT = "Until you do, gear and items here only count what you carry and wear.";

	private static final DateTimeFormatter SCANNED = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

	private PanelModel()
	{
	}

	/** A message shown on its own, instead of advice. */
	@Value
	static class Message
	{
		String title;
		String text;
	}

	/** A highlighted note above the advice. */
	@Value
	static class Notice
	{
		enum Tone
		{
			/** Something the player can do to get better advice (open the bank). */
			PROMPT,
			/** Something is missing for this task. */
			WARNING,
			/** Neutral: why there is little to show. */
			INFO,
		}

		Tone tone;
		String title;
		String text;
	}

	@Value
	static class Footer
	{
		/** Empty when logged out: the bank belongs to a RuneScape profile. */
		Optional<String> bankScanned;
		Optional<String> dataVersion;
	}

	static Optional<Message> message(PanelState state)
	{
		switch (state.getStatus())
		{
			case LOGGED_OUT:
				return Optional.of(new Message("Not logged in", "Log in and your slayer task's briefing shows here."));
			case NO_TASK:
				return Optional.of(new Message("No slayer task",
					"Get a task from any slayer master and its briefing shows here."));
			case DATA_FAILED:
				return Optional.of(new Message("Data failed to load",
					"Slayer Briefing could not read its bundled data, so it has no advice. Updating the plugin "
						+ "should fix this."));
			case UNAVAILABLE:
				return Optional.of(new Message("Advice unavailable",
					"Something went wrong working out this task. It is tried again when your task, items or "
						+ "settings change."));
			case COMPUTING:
				// With earlier advice for the task, keep showing it: a message per kill would flicker.
				return state.getAdvice().isPresent() ? Optional.empty()
					: Optional.of(new Message("Working out your task...", "This takes a moment."));
			default:
				return Optional.empty();
		}
	}

	static ImmutableList<Notice> notices(PanelState state)
	{
		List<Notice> out = new ArrayList<>();
		if (state.getStatus() == PanelState.Status.LOGGED_OUT)
		{
			return ImmutableList.of();
		}
		Optional<TaskAdvice> advice = state.getAdvice();
		boolean bankUnknown = advice.map(a -> a.hasWarning(AdviceWarning.Kind.BANK_NEVER_SCANNED))
			.orElse(!state.getBankScannedAt().isPresent());
		if (bankUnknown)
		{
			out.add(new Notice(Notice.Tone.PROMPT, BANK_PROMPT_TITLE, BANK_PROMPT_TEXT));
		}
		else if (state.isBankOld())
		{
			out.add(new Notice(Notice.Tone.PROMPT, BANK_OLD_TITLE, BANK_OLD_TEXT));
		}
		if (!advice.isPresent())
		{
			return ImmutableList.copyOf(out);
		}
		TaskAdvice a = advice.get();
		for (TaskItemStatus item : a.getTaskItems())
		{
			if (item.isMissing())
			{
				out.add(new Notice(Notice.Tone.WARNING, "Missing " + item.getItem().getLabel(),
					item.getItem().getReason()));
			}
		}
		for (AdviceWarning w : a.getWarnings())
		{
			switch (w.getKind())
			{
				case NO_LOADOUT:
					out.add(new Notice(Notice.Tone.WARNING, "Nothing you own can damage it", w.getText()));
					break;
				case UNKNOWN_TASK:
					out.add(new Notice(Notice.Tone.INFO, "No data for this task yet", w.getText()));
					break;
				case NO_MONSTER:
					out.add(new Notice(Notice.Tone.INFO, "No monster data for this task", w.getText()));
					break;
				default:
					// The others belong to a section (location, gear) and are shown there.
					break;
			}
		}
		return ImmutableList.copyOf(out);
	}

	static Footer footer(PanelState state, ZoneId zone)
	{
		Optional<String> bank = state.getStatus() == PanelState.Status.LOGGED_OUT ? Optional.empty()
			: Optional.of(state.getBankScannedAt().map(t -> scanned(t, zone)).orElse("never"));
		return new Footer(bank, state.getDataVersion());
	}

	/** True when a bank snapshot exists and is older than {@link #BANK_OLD_AFTER} at {@code now}. */
	public static boolean isBankOld(Optional<Instant> scannedAt, Instant now)
	{
		return scannedAt.map(t -> t.plus(BANK_OLD_AFTER).isBefore(now)).orElse(false);
	}

	static String scanned(Instant time, ZoneId zone)
	{
		return SCANNED.format(time.atZone(zone));
	}

	/** "cache 2026-12-01-rev243, wiki 2026-12-08". */
	public static String dataVersion(DataVersion version)
	{
		String wiki = version.getWikiFetchedAt();
		return "cache " + version.getCacheRelease() + ", wiki " + (wiki.length() >= 10 ? wiki.substring(0, 10) : wiki);
	}

	/** First letter upper case, the rest lower: "SUPER_COMBAT" -> "Super combat". */
	static String words(String enumName)
	{
		return RequirementText.words(enumName);
	}
}
