package com.slayercompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.slayercompanion.task.TaskState;
import com.slayercompanion.ui.panel.PanelState;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.Test;

/** {@link SlayerCompanionPlugin#panelState}: updater status + tracker status → what the panel says. */
public class PanelStateMappingTest
{
	private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

	private static PanelState map(AdviceUpdate.Status status, TaskState.Status task)
	{
		return SlayerCompanionPlugin.panelState(new AdviceUpdate(status, Optional.empty()), task, Optional.empty(),
			Optional.empty(), NOW);
	}

	@Test
	public void idleFollowsTheTracker()
	{
		assertEquals(PanelState.Status.LOGGED_OUT, map(AdviceUpdate.Status.IDLE, TaskState.Status.LOGGED_OUT)
			.getStatus());
		assertEquals(PanelState.Status.NO_TASK, map(AdviceUpdate.Status.IDLE, TaskState.Status.NO_TASK).getStatus());
		assertEquals("a task the updater has not seen yet", PanelState.Status.COMPUTING,
			map(AdviceUpdate.Status.IDLE, TaskState.Status.ACTIVE).getStatus());
	}

	@Test
	public void updaterStatusesMapOneToOne()
	{
		assertEquals(PanelState.Status.COMPUTING, map(AdviceUpdate.Status.COMPUTING, TaskState.Status.ACTIVE)
			.getStatus());
		assertEquals(PanelState.Status.DATA_FAILED, map(AdviceUpdate.Status.DATA_FAILED,
			TaskState.Status.LOGGED_OUT).getStatus());
		assertEquals(PanelState.Status.UNAVAILABLE, map(AdviceUpdate.Status.FAILED, TaskState.Status.ACTIVE)
			.getStatus());
	}

	@Test
	public void bankAgeIsJudgedAtBuildTime()
	{
		PanelState old = SlayerCompanionPlugin.panelState(AdviceUpdate.IDLE, TaskState.Status.NO_TASK,
			Optional.of(NOW.minus(Duration.ofDays(15))), Optional.empty(), NOW);
		assertTrue(old.isBankOld());
		PanelState recent = SlayerCompanionPlugin.panelState(AdviceUpdate.IDLE, TaskState.Status.NO_TASK,
			Optional.of(NOW.minus(Duration.ofDays(2))), Optional.empty(), NOW);
		assertFalse(recent.isBankOld());
	}
}
