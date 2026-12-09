package com.slayercompanion;

import com.google.common.annotations.VisibleForTesting;
import com.slayercompanion.advice.PathTarget;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.task.TaskState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.ItemVariationMapping;

/**
 * Optional link to the Shortest Path hub plugin, through RuneLite's {@link PluginMessage}s (the API Shortest Path
 * documents in its {@code docs/Cross-plugin-communication.md}). Without Shortest Path the messages go nowhere and
 * nothing changes.
 *
 * <p>It never clears a path the player made: before clearing it asks Shortest Path what it is showing
 * ({@code getTarget}) and clears only when that is still the set of targets this plugin sent.
 *
 * <p>Threading: every message is posted, and all state is touched, on the client thread.
 */
@Slf4j
@Singleton
public class ShortestPathBridge
{
	static final String NAMESPACE = "shortestpath";
	/** How long {@link #stop()} waits for Shortest Path's answer before it stops listening. */
	static final long STOP_TIMEOUT_SECONDS = 5;
	private static final String ID_PREFIX = "slayer-briefing-";

	private final EventBus eventBus;
	private final ClientThread clientThread;
	private final ScheduledExecutorService executor;

	// Client thread only.
	/** The targets of the path this plugin set and has not cleared yet; null when none. */
	private Set<WorldPoint> ours;
	private TaskKey oursTask;
	/** Clears waiting for Shortest Path's {@code currentTarget}: request id → targets sent. */
	private final Map<String, Set<WorldPoint>> pendingClears = new HashMap<>();
	private int nextId;
	/** The task the last advice was for; empty after "no task" (so the next task is new). */
	private Optional<TaskKey> lastTask = Optional.empty();
	private boolean stopping;

	// Guarded by this.
	private boolean registered;

	@Inject
	ShortestPathBridge(EventBus eventBus, ClientThread clientThread, ScheduledExecutorService executor)
	{
		this.eventBus = eventBus;
		this.clientThread = clientThread;
		this.executor = executor;
	}

	/** Plugin start (EDT): listen for Shortest Path's answers. */
	public void start()
	{
		// Registered on the client thread, after a stop() still queued there, so that stop cannot undo it.
		clientThread.invoke(() ->
		{
			stopping = false;
			register();
		});
	}

	private synchronized void register()
	{
		if (!registered)
		{
			eventBus.register(this);
			registered = true;
		}
	}

	/**
	 * Plugin stop (EDT): clears the path this plugin set, if it is still shown, then stops listening once Shortest
	 * Path has answered (or after {@link #STOP_TIMEOUT_SECONDS}, when it is not installed).
	 */
	public void stop()
	{
		clientThread.invoke(() ->
		{
			stopping = true;
			lastTask = Optional.empty();
			clearIfOurs();
			if (pendingClears.isEmpty())
			{
				unregister();
			}
			else
			{
				executor.schedule(() -> clientThread.invoke(this::finishStop), STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
			}
		});
	}

	private void finishStop()
	{
		if (stopping)
		{
			pendingClears.clear();
			unregister();
		}
	}

	private synchronized void unregister()
	{
		if (registered)
		{
			eventBus.unregister(this);
			registered = false;
		}
	}

	/** A panel button (any thread): path to the nearest spot of one location of this advice. */
	public void showPath(TaskAdvice advice, String locationId)
	{
		clientThread.invoke(() -> postPath(advice, locationId));
	}

	/**
	 * Every advice update (any thread). Clears our path when the task ends or changes, or on logout; with
	 * {@code auto}, draws one for a new task.
	 */
	public void onAdvice(AdviceUpdate update, TaskState.Status trackerStatus, boolean auto)
	{
		clientThread.invoke(() -> handle(update, trackerStatus, auto));
	}

	private void handle(AdviceUpdate update, TaskState.Status trackerStatus, boolean auto)
	{
		if (stopping)
		{
			// An update that raced the plugin's stop: the plugin is off, so no new path.
			return;
		}
		switch (update.getStatus())
		{
			case IDLE:
				if (trackerStatus != TaskState.Status.LOGGED_OUT)
				{
					// Task finished (or none): the next one is new, even if it is the same monster again.
					lastTask = Optional.empty();
				}
				clearIfOurs();
				return;
			case COMPUTING:
				if (!update.getAdvice().isPresent())
				{
					// Published only for a task the updater has not seen yet.
					clearIfOurs();
				}
				return;
			case READY:
			{
				TaskAdvice advice = update.getAdvice().get();
				TaskKey task = advice.getHeader().getTask();
				Optional<String> to = advice.defaultPathLocation();
				boolean draw = auto && !lastTask.equals(Optional.of(task)) && to.isPresent();
				lastTask = Optional.of(task);
				if (draw)
				{
					// The new path replaces whatever is shown, ours included: nothing to clear first.
					postPath(advice, to.get());
				}
				else if (ours != null && !task.equals(oursTask))
				{
					clearIfOurs();
				}
				return;
			}
			default:
				// Data or advice failed: keep whatever is shown.
		}
	}

	private void postPath(TaskAdvice advice, String locationId)
	{
		if (stopping)
		{
			return;
		}
		List<PathTarget> spots = advice.pathTargets(locationId);
		if (spots.isEmpty())
		{
			return;
		}
		List<Object> targets = new ArrayList<>();
		Set<WorldPoint> points = new HashSet<>();
		for (PathTarget t : spots)
		{
			WorldPoint point = new WorldPoint(t.getX(), t.getY(), t.getPlane());
			points.add(point);
			if (t.getRequirements().isEmpty())
			{
				targets.add(point);
			}
			else
			{
				Map<String, Object> target = new HashMap<>();
				target.put("point", point);
				target.put("requirements", requirements(t));
				targets.add(target);
			}
		}
		Map<String, Object> data = new HashMap<>();
		data.put("target", targets);
		eventBus.post(new PluginMessage(NAMESPACE, "path", data));
		// Checks still waiting describe what Shortest Path showed before this path (it answers with the state at
		// the time it was asked), so acting on them would clear this new path.
		pendingClears.clear();
		ours = points;
		oursTask = advice.getHeader().getTask();
		log.debug("asked Shortest Path for a path to {} targets", targets.size());
	}

	/**
	 * Shortest Path matches item ids exactly and adds no variants; our ids are canonical (one per stat group), so
	 * each group is widened with RuneLite's item variations (charged, ornamented, ...), as its documentation
	 * suggests.
	 */
	private static List<Map<Integer, Integer>> requirements(PathTarget target)
	{
		List<Map<Integer, Integer>> groups = new ArrayList<>();
		for (Map<Integer, Integer> group : target.getRequirements())
		{
			Map<Integer, Integer> any = new LinkedHashMap<>();
			group.forEach((id, qty) ->
			{
				any.merge(id, qty, Math::min);
				for (Integer variant : ItemVariationMapping.getVariations(ItemVariationMapping.map(id)))
				{
					any.merge(variant, qty, Math::min);
				}
			});
			groups.add(any);
		}
		return groups;
	}

	private void clearIfOurs()
	{
		if (ours == null)
		{
			return;
		}
		String id = ID_PREFIX + nextId++;
		pendingClears.put(id, ours);
		ours = null;
		oursTask = null;
		Map<String, Object> data = new HashMap<>();
		data.put("id", id);
		eventBus.post(new PluginMessage(NAMESPACE, "getTarget", data));
	}

	@Subscribe
	public void onPluginMessage(PluginMessage event)
	{
		if (!NAMESPACE.equals(event.getNamespace()) || !"currentTarget".equals(event.getName())
			|| event.getData() == null)
		{
			return;
		}
		Object id = event.getData().get("id");
		Set<WorldPoint> sent = id instanceof String ? pendingClears.remove(id) : null;
		if (sent == null)
		{
			return;
		}
		if (Boolean.TRUE.equals(event.getData().get("set")) && sent.equals(points(event.getData().get("target"))))
		{
			eventBus.post(new PluginMessage(NAMESPACE, "clear", new HashMap<>()));
			log.debug("cleared the Shortest Path path this plugin set");
		}
		if (stopping && pendingClears.isEmpty())
		{
			unregister();
		}
	}

	/** The points of Shortest Path's {@code currentTarget} list: plain points, or maps with a {@code point}. */
	@VisibleForTesting
	static Set<WorldPoint> points(Object targets)
	{
		Set<WorldPoint> out = new HashSet<>();
		if (!(targets instanceof Collection<?>))
		{
			return out;
		}
		for (Object t : (Collection<?>) targets)
		{
			Object point = t instanceof Map<?, ?> ? ((Map<?, ?>) t).get("point") : t;
			if (point instanceof WorldPoint)
			{
				out.add((WorldPoint) point);
			}
		}
		return out;
	}

	@VisibleForTesting
	synchronized boolean isRegistered()
	{
		return registered;
	}
}
