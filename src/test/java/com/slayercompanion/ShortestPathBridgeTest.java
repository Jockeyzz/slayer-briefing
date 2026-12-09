package com.slayercompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.PathTarget;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.fixtures.FakeClient;
import com.slayercompanion.task.TaskState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/** The Shortest Path link on a real event bus, with a stand-in that answers like Shortest Path does. */
public class ShortestPathBridgeTest
{
	private static final GameData DATA = TestGameData.get();

	private final FakeClient fake = new FakeClient();
	private final ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
	private final ShortestPathBridge bridge = new ShortestPathBridge(fake.eventBus(), fake.clientThread(), executor);
	private final FakeShortestPath sp = new FakeShortestPath();

	private TaskAdvice first;
	private TaskAdvice second;
	/** An advice whose chosen location and at least one other offered place both have targets. */
	private TaskAdvice several;

	/**
	 * Answers {@code getTarget} with {@code currentTarget}, like Shortest Path's PluginMessageHandler: the shown
	 * targets as WorldPoints, or maps with a point for targets with requirements.
	 */
	static final class FakeShortestPath
	{
		final List<PluginMessage> received = new ArrayList<>();
		Object shown;
		boolean installed = true;

		@Subscribe
		public void onPluginMessage(PluginMessage m)
		{
			if (!installed || !ShortestPathBridge.NAMESPACE.equals(m.getNamespace()) || "currentTarget".equals(m.getName()))
			{
				return;
			}
			received.add(m);
			switch (m.getName())
			{
				case "path":
					shown = m.getData().get("target");
					break;
				case "clear":
					shown = null;
					break;
				case "getTarget":
				{
					Map<String, Object> answer = new HashMap<>();
					answer.put("id", m.getData().get("id"));
					answer.put("set", shown != null);
					if (shown != null)
					{
						answer.put("target", new ArrayList<>((Collection<?>) shown));
					}
					// Shortest Path answers on a later client-thread turn (clientThread.invokeLater).
					postLater.add(new PluginMessage(ShortestPathBridge.NAMESPACE, "currentTarget", answer));
					break;
				}
				default:
			}
		}

		final List<PluginMessage> postLater = new ArrayList<>();

		List<String> names()
		{
			return received.stream().filter(m -> ShortestPathBridge.NAMESPACE.equals(m.getNamespace()))
				.map(PluginMessage::getName).collect(Collectors.toList());
		}
	}

	@Before
	public void setUp()
	{
		fake.register(sp);
		Archetype maxed = Archetypes.maxedMain();
		AdviceService service = new AdviceService(DATA);
		List<TaskAdvice> withTargets = new ArrayList<>();
		for (SlayerTaskDef def : AdviceFixtures.holdableTasks(DATA))
		{
			TaskAdvice a = service.build(AdviceFixtures.assigned(def), maxed.getProfile(), maxed.getItems(),
				AdviceOptions.DEFAULTS);
			if (a.defaultPathLocation().isPresent())
			{
				withTargets.add(a);
				if (several == null && distinctLocations(a) > 1)
				{
					several = a;
				}
			}
		}
		first = withTargets.get(0);
		second = withTargets.get(1);
		bridge.start();
		run();
	}

	private static long distinctLocations(TaskAdvice a)
	{
		return a.getPathTargets().stream().map(PathTarget::getLocationId).distinct().count();
	}

	/** The panel's "Show path": the chosen location. */
	private void show(TaskAdvice a)
	{
		bridge.showPath(a, a.defaultPathLocation().get());
	}

	private static Set<WorldPoint> points(List<PathTarget> targets)
	{
		return targets.stream().map(t -> new WorldPoint(t.getX(), t.getY(), t.getPlane())).collect(Collectors.toSet());
	}

	/** One client-thread turn, including Shortest Path's answers. */
	private void run()
	{
		fake.runClientThread();
		while (!sp.postLater.isEmpty())
		{
			fake.post(sp.postLater.remove(0));
			fake.runClientThread();
		}
	}

	@Test
	public void buttonPostsOnePathMessageWithTheTargetsOnTheClientThread()
	{
		show(first);
		assertEquals("nothing until the client thread runs", List.of(), sp.names());
		run();
		assertEquals(List.of("path"), sp.names());
		Map<String, Object> data = sp.received.get(0).getData();
		assertEquals(Set.of("target"), data.keySet());
		List<PathTarget> chosen = first.pathTargets(first.defaultPathLocation().get());
		assertEquals(points(chosen), ShortestPathBridge.points(data.get("target")));
		assertEquals(chosen.size(), ((Collection<?>) data.get("target")).size());
	}

	@Test
	public void eachOfferedPlaceGetsAPathToItsOwnSpotsOnly()
	{
		String chosen = several.defaultPathLocation().get();
		String other = several.getPathTargets().stream().map(PathTarget::getLocationId).filter(id -> !id.equals(chosen))
			.findFirst().get();
		bridge.showPath(several, other);
		run();
		assertEquals(points(several.pathTargets(other)), ShortestPathBridge.points(sp.shown));
		show(several);
		run();
		assertEquals(points(several.pathTargets(chosen)), ShortestPathBridge.points(sp.shown));
		bridge.showPath(several, "no/such-location");
		run();
		assertEquals("an unknown place sends nothing", List.of("path", "path"), sp.names());
	}

	@Test
	public void requirementsAreSentAsItemGroupsWithVariants()
	{
		PathTarget t = first.pathTargets(first.defaultPathLocation().get()).get(0);
		// A light source group: any lit candle lantern (4531) or oil lamp (4524).
		PathTarget withItems = new PathTarget(t.getX(), t.getY(), t.getPlane(), t.getLocationId(),
			com.google.common.collect.ImmutableList.of(com.google.common.collect.ImmutableMap.of(4531, 1, 4524, 1)));
		bridge.showPath(first.toBuilder().pathTargets(com.google.common.collect.ImmutableList.of(withItems)).build(),
			t.getLocationId());
		run();
		Object target = ((List<?>) sp.received.get(0).getData().get("target")).get(0);
		assertTrue(target instanceof Map);
		@SuppressWarnings("unchecked")
		List<Map<Integer, Integer>> groups = (List<Map<Integer, Integer>>) ((Map<String, Object>) target)
			.get("requirements");
		assertEquals(1, groups.size());
		assertTrue(groups.get(0).keySet().containsAll(Set.of(4531, 4524)));
		assertEquals(new WorldPoint(t.getX(), t.getY(), t.getPlane()), ((Map<?, ?>) target).get("point"));
	}

	@Test
	public void taskChangeClearsOurPathAfterCheckingItIsStillShown()
	{
		show(first);
		run();
		bridge.onAdvice(AdviceUpdate.ready(second), TaskState.Status.ACTIVE, false);
		run();
		assertEquals(List.of("path", "getTarget", "clear"), sp.names());
	}

	@Test
	public void aPathThePlayerSetIsNeverCleared()
	{
		show(first);
		run();
		// The player picks their own destination in Shortest Path.
		sp.shown = List.of(new WorldPoint(3200, 3200, 0));
		bridge.onAdvice(AdviceUpdate.IDLE, TaskState.Status.LOGGED_OUT, false);
		run();
		assertEquals(List.of("path", "getTarget"), sp.names());

		// Nothing of ours shown: not even a question.
		bridge.onAdvice(AdviceUpdate.ready(second), TaskState.Status.ACTIVE, false);
		bridge.onAdvice(AdviceUpdate.IDLE, TaskState.Status.NO_TASK, false);
		run();
		assertEquals(List.of("path", "getTarget"), sp.names());
	}

	@Test
	public void killsOnTheSameTaskKeepThePath()
	{
		show(first);
		run();
		TaskAdvice kill = first.toBuilder().header(new com.slayercompanion.advice.TaskHeader(first.getHeader().getTask(),
			first.getHeader().getTaskName(), first.getHeader().getRemaining() - 1, first.getHeader().getInitialAmount(),
			first.getHeader().getMaster(), first.getHeader().getMasterName(), first.getHeader().getKonarArea(),
			first.getHeader().isBoss(), first.getHeader().getSlayerLevel(), first.getHeader().getMonsterCombatLevel()))
			.build();
		bridge.onAdvice(AdviceUpdate.ready(kill), TaskState.Status.ACTIVE, false);
		bridge.onAdvice(new AdviceUpdate(AdviceUpdate.Status.COMPUTING, java.util.Optional.of(kill)),
			TaskState.Status.ACTIVE, false);
		run();
		assertEquals(List.of("path"), sp.names());
	}

	@Test
	public void logoutAndNewTaskWhileComputingClearOurPath()
	{
		show(first);
		run();
		bridge.onAdvice(AdviceUpdate.of(AdviceUpdate.Status.COMPUTING), TaskState.Status.ACTIVE, false);
		run();
		assertEquals(List.of("path", "getTarget", "clear"), sp.names());
	}

	@Test
	public void autoPathOncePerNewTask()
	{
		bridge.onAdvice(AdviceUpdate.ready(first), TaskState.Status.ACTIVE, true);
		bridge.onAdvice(AdviceUpdate.ready(first), TaskState.Status.ACTIVE, true);
		run();
		assertEquals(List.of("path"), sp.names());

		// Logging out and back in to the same task is not a new task (our path is cleared on logout).
		bridge.onAdvice(AdviceUpdate.IDLE, TaskState.Status.LOGGED_OUT, true);
		bridge.onAdvice(AdviceUpdate.ready(first), TaskState.Status.ACTIVE, true);
		run();
		assertEquals(List.of("path", "getTarget", "clear"), sp.names());

		// Finished, then the same monster assigned again: new.
		bridge.onAdvice(AdviceUpdate.IDLE, TaskState.Status.NO_TASK, true);
		bridge.onAdvice(AdviceUpdate.ready(first), TaskState.Status.ACTIVE, true);
		run();
		assertEquals(List.of("path", "getTarget", "clear", "path"), sp.names());

		// A different task: the new path simply replaces ours.
		bridge.onAdvice(AdviceUpdate.ready(second), TaskState.Status.ACTIVE, true);
		run();
		assertEquals(List.of("path", "getTarget", "clear", "path", "path"), sp.names());
		assertEquals(points(second.pathTargets(second.defaultPathLocation().get())), ShortestPathBridge.points(sp.shown));
	}

	@Test
	public void aCheckStillWaitingNeverClearsANewerPath()
	{
		show(first);
		run();
		// Logout starts a check; before Shortest Path answers (with the old targets), the player clicks the button.
		bridge.onAdvice(AdviceUpdate.IDLE, TaskState.Status.LOGGED_OUT, false);
		fake.runClientThread();
		show(second);
		run();
		assertEquals(List.of("path", "getTarget", "path"), sp.names());
	}

	@Test
	public void autoOffNeverDraws()
	{
		bridge.onAdvice(AdviceUpdate.ready(first), TaskState.Status.ACTIVE, false);
		bridge.onAdvice(AdviceUpdate.ready(second), TaskState.Status.ACTIVE, false);
		run();
		assertEquals(List.of(), sp.names());
	}

	@Test
	public void stopClearsOurPathThenStopsListening()
	{
		show(first);
		run();
		bridge.stop();
		run();
		assertEquals(List.of("path", "getTarget", "clear"), sp.names());
		assertFalse(bridge.isRegistered());
	}

	@Test
	public void stopWithoutShortestPathGivesUpAfterTheTimeout()
	{
		sp.installed = false;
		show(first);
		run();
		bridge.stop();
		run();
		assertTrue("still waiting for an answer", bridge.isRegistered());
		ArgumentCaptor<Runnable> timeout = ArgumentCaptor.forClass(Runnable.class);
		verify(executor).schedule(timeout.capture(), eq(ShortestPathBridge.STOP_TIMEOUT_SECONDS), eq(TimeUnit.SECONDS));
		timeout.getValue().run();
		run();
		assertFalse(bridge.isRegistered());
	}

	@Test
	public void stopWithoutOurPathStopsListeningAtOnce()
	{
		bridge.stop();
		run();
		assertFalse(bridge.isRegistered());
		verify(executor, never()).schedule(any(Runnable.class), anyLong(), any());
		assertEquals(List.of(), sp.names());
	}
}
