package com.slayercompanion.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import java.util.Collection;
import java.util.stream.Collectors;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

/**
 * Every task in {@code tasks.json} resolves through the tracker when the game reports it.
 */
@RunWith(Parameterized.class)
public class SlayerTaskTrackerAllTasksTest
{
	private static final int DURADEL = 5;

	@Parameterized.Parameters(name = "{1}")
	public static Collection<Object[]> tasks()
	{
		return TestGameData.get().tasks().stream()
			.map(t -> new Object[]{t, t.getKey() + " " + t.getName()})
			.collect(Collectors.toList());
	}

	private final SlayerTaskDef def;

	public SlayerTaskTrackerAllTasksTest(SlayerTaskDef def, String label)
	{
		this.def = def;
	}

	@Test
	public void resolves()
	{
		TrackerHarness h = new TrackerHarness().loggedIn();
		h.assign(def.getKey(), 37, DURADEL);
		h.fake.runClientThread();

		SlayerTask task = h.task();
		assertTrue(task.isKnown());
		assertEquals(def.getKey(), task.getKey());
		assertEquals(def, task.getDefinition().get());
		assertEquals(def.getName(), task.getName());
		assertEquals(37, task.getRemaining());
	}
}
