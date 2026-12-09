package com.slayercompanion.ui.panel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.DataVersion;
import java.awt.FontMetrics;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import javax.swing.JLabel;
import org.junit.Test;

public class PanelModelTest
{
	@Test
	public void messagesPerStatus()
	{
		assertEquals("Not logged in", PanelModel.message(PanelState.LOGGED_OUT).get().getTitle());
		assertEquals("No slayer task", PanelModel.message(PanelState.builder().status(PanelState.Status.NO_TASK)
			.build()).get().getTitle());
		assertTrue(PanelModel.message(PanelState.builder().status(PanelState.Status.COMPUTING).build()).isPresent());
		PanelState computingWithAdvice = PanelStates.byName("normal").get().getState().toBuilder()
			.status(PanelState.Status.COMPUTING).build();
		assertFalse("earlier advice stays, no flicker", PanelModel.message(computingWithAdvice).isPresent());
		assertFalse(PanelModel.message(PanelStates.byName("normal").get().getState()).isPresent());
	}

	@Test
	public void bankPromptOnlyWhenLoggedInAndNeverScanned()
	{
		assertTrue(PanelModel.notices(PanelState.LOGGED_OUT).isEmpty());
		PanelState noTask = PanelState.builder().status(PanelState.Status.NO_TASK).build();
		assertEquals(PanelModel.Notice.Tone.PROMPT, PanelModel.notices(noTask).get(0).getTone());
		PanelState scanned = noTask.toBuilder().bankScannedAt(Optional.of(PanelStates.BANK_SCANNED)).build();
		assertTrue(PanelModel.notices(scanned).isEmpty());
	}

	@Test
	public void failureStatesHaveTheirOwnMessage()
	{
		assertEquals("Data failed to load", PanelModel.message(PanelState.builder()
			.status(PanelState.Status.DATA_FAILED).build()).get().getTitle());
		assertEquals("Advice unavailable", PanelModel.message(PanelState.builder()
			.status(PanelState.Status.UNAVAILABLE).build()).get().getTitle());
	}

	@Test
	public void oldBankSnapshotPromptsARescan()
	{
		Instant now = Instant.parse("2026-12-08T12:00:00Z");
		assertFalse(PanelModel.isBankOld(Optional.empty(), now));
		assertFalse(PanelModel.isBankOld(Optional.of(now.minus(PanelModel.BANK_OLD_AFTER)), now));
		assertTrue(PanelModel.isBankOld(Optional.of(now.minus(PanelModel.BANK_OLD_AFTER).minusSeconds(1)), now));

		PanelState old = PanelState.builder().status(PanelState.Status.NO_TASK)
			.bankScannedAt(Optional.of(now.minus(Duration.ofDays(30)))).bankOld(true).build();
		assertEquals(PanelModel.BANK_OLD_TITLE, PanelModel.notices(old).get(0).getTitle());
		PanelState fresh = old.toBuilder().bankOld(false).build();
		assertTrue(PanelModel.notices(fresh).isEmpty());
		PanelState loggedOut = old.toBuilder().status(PanelState.Status.LOGGED_OUT).build();
		assertTrue(PanelModel.notices(loggedOut).isEmpty());
	}

	@Test
	public void footerText()
	{
		PanelState state = PanelState.builder().status(PanelState.Status.NO_TASK)
			.bankScannedAt(Optional.of(PanelStates.BANK_SCANNED)).build();
		assertEquals(Optional.of("8 Dec 2026, 14:03"), PanelModel.footer(state, PanelStates.ZONE).getBankScanned());
		assertEquals(Optional.of("never"), PanelModel.footer(state.toBuilder().bankScannedAt(Optional.empty())
			.build(), PanelStates.ZONE).getBankScanned());
		assertEquals(Optional.empty(), PanelModel.footer(PanelState.LOGGED_OUT, PanelStates.ZONE).getBankScanned());
		DataVersion v = new DataVersion("abc", "2026-12-01-rev243", "2026-12-08T06:38:37Z", ImmutableMap.of());
		assertEquals("cache 2026-12-01-rev243, wiki 2026-12-08", PanelModel.dataVersion(v));
	}

	@Test
	public void wrapKeepsEveryLineWithinWidth()
	{
		FontMetrics fm = new JLabel().getFontMetrics(PanelUi.small());
		String text = "Kourend Castle Teleport: Needs quest Client of Kourend; Needs runes: 1 Water rune "
			+ "Supercalifragilisticexpialidocious-without-spaces-at-all";
		List<String> lines = PanelUi.wrap(text, fm, 120);
		assertTrue(lines.size() > 3);
		for (String line : lines)
		{
			assertTrue(line, fm.stringWidth(line) <= 120);
		}
		assertEquals(text.replace(" ", ""), String.join("", lines).replace(" ", ""));
	}
}
