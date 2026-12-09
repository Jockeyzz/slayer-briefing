package com.slayercompanion;

import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.items.OwnedItemsTracker;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.player.PlayerProfileReader;
import com.slayercompanion.task.SlayerTask;
import com.slayercompanion.task.SlayerTaskTracker;
import com.slayercompanion.task.TaskState;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;

/**
 * Recomputes the advice on the executor whenever the task, owned items, profile or config change, and hands the
 * newest result to a sink.
 *
 * <p>Requests are debounced by {@link #DEBOUNCE_MS}, so a burst (several trackers changing on one tick, a config
 * edit) costs one computation. Every request bumps a generation number: a newer request cancels the computation in
 * flight and a superseded result is never published. Failures are logged once per task and cause and become
 * {@link AdviceUpdate.Status#FAILED}; nothing retries by itself, so a broken task cannot loop.
 *
 * <p>Threads: {@link #requestUpdate} from any thread; computation and the sink on the executor, except the final
 * {@link AdviceUpdate#IDLE} from {@link #stop}, which runs on the caller's thread.
 */
@Slf4j
@Singleton
public class AdviceUpdater
{
	static final long DEBOUNCE_MS = 50;
	static final long QUANTITY_UPDATE_MS = 3000;

	private static final Consumer<AdviceUpdate> NO_SINK = u ->
	{
	};

	private final GameDataProvider dataProvider;
	private final SlayerTaskTracker taskTracker;
	private final OwnedItemsTracker itemsTracker;
	private final PlayerProfileReader profileReader;
	private final ScheduledExecutorService executor;
	private final SlayerCompanionConfig config;

	private final AtomicLong generation = new AtomicLong();
	private final Consumer<TaskState> onTask = s -> requestUpdate();
	private final Consumer<OwnedItems> onItems = this::itemsChanged;
	private final Consumer<Optional<PlayerProfile>> onProfile = p -> requestUpdate();

	/** Makes the "still the current generation" check and the hand-off to the sink atomic with respect to stop(). */
	private final Object publishLock = new Object();
	private volatile Consumer<AdviceUpdate> sink = NO_SINK;
	private volatile boolean running;
	private final AtomicBoolean quantityUpdatePending = new AtomicBoolean();
	// Client thread only (the items listener).
	private Object lastItemsShape;

	// Guarded by "this"; touched by the executor thread, and cleared from stop().
	private AdviceService service;
	private GameData serviceData;
	private TaskAdvice lastAdvice;
	/** What lastAdvice was built from, with the remaining count left out (a kill changes only the header). */
	private Inputs lastInputs;
	private String loggedFailure;

	@Inject
	AdviceUpdater(GameDataProvider dataProvider, SlayerTaskTracker taskTracker, OwnedItemsTracker itemsTracker,
		PlayerProfileReader profileReader, ScheduledExecutorService executor, SlayerCompanionConfig config)
	{
		this.dataProvider = dataProvider;
		this.taskTracker = taskTracker;
		this.itemsTracker = itemsTracker;
		this.profileReader = profileReader;
		this.executor = executor;
		this.config = config;
	}

	public void start(Consumer<AdviceUpdate> sink)
	{
		this.sink = sink;
		running = true;
		taskTracker.addListener(onTask);
		itemsTracker.addListener(onItems);
		profileReader.addListener(onProfile);
		requestUpdate();
	}

	public void stop()
	{
		running = false;
		taskTracker.removeListener(onTask);
		itemsTracker.removeListener(onItems);
		profileReader.removeListener(onProfile);
		Consumer<AdviceUpdate> last;
		synchronized (publishLock)
		{
			generation.incrementAndGet();
			last = sink;
			sink = NO_SINK;
		}
		last.accept(AdviceUpdate.IDLE);
		// The computation in flight sees the new generation and gives up; caches go so nothing outlives the plugin.
		executor.execute(this::clear);
	}

	/** Any thread. Does nothing while stopped. */
	public void requestUpdate()
	{
		if (!running)
		{
			return;
		}
		long gen = generation.incrementAndGet();
		executor.schedule(() -> compute(gen), DEBOUNCE_MS, TimeUnit.MILLISECONDS);
	}

	/**
	 * Client thread. New or lost items, or a new bank snapshot, update at once; quantity-only changes (ammo fired,
	 * runes cast, food eaten: nearly every tick in combat) update at most once per {@link #QUANTITY_UPDATE_MS}.
	 */
	private void itemsChanged(OwnedItems items)
	{
		Object shape = shape(items);
		if (!shape.equals(lastItemsShape))
		{
			lastItemsShape = shape;
			requestUpdate();
		}
		else if (running && quantityUpdatePending.compareAndSet(false, true))
		{
			executor.schedule(() ->
			{
				quantityUpdatePending.set(false);
				requestUpdate();
			}, QUANTITY_UPDATE_MS, TimeUnit.MILLISECONDS);
		}
	}

	private static Object shape(OwnedItems items)
	{
		List<Object> shape = new ArrayList<>();
		for (ItemStorage storage : ItemStorage.values())
		{
			shape.add(items.isSeen(storage) ? items.contents(storage).keySet() : null);
		}
		shape.add(items.getBankCapturedAt());
		return shape;
	}

	private synchronized void clear()
	{
		service = null;
		serviceData = null;
		lastAdvice = null;
		lastInputs = null;
		loggedFailure = null;
	}

	private synchronized void compute(long gen)
	{
		if (gen != generation.get())
		{
			return;
		}
		if (dataProvider.getStatus() == GameDataProvider.Status.FAILED)
		{
			// Without data the task tracker never sees a task, so this comes before the task check.
			publish(gen, AdviceUpdate.of(AdviceUpdate.Status.DATA_FAILED));
			return;
		}
		Optional<SlayerTask> task = taskTracker.getState().getTask();
		if (!task.isPresent())
		{
			// Published every time: the views tell "logged out" from "no task" by the tracker, which changed.
			lastAdvice = null;
			publish(gen, AdviceUpdate.IDLE);
			return;
		}
		Optional<TaskAdvice> previous = Optional.ofNullable(lastAdvice)
			.filter(a -> a.getHeader().getTask().equals(task.get().getKey()));
		AdviceUpdate computing = new AdviceUpdate(AdviceUpdate.Status.COMPUTING, previous);
		Optional<GameData> data = dataProvider.get();
		Optional<PlayerProfile> profile = profileReader.getProfile();
		if (!data.isPresent() || !profile.isPresent())
		{
			// Data still loading or levels not read yet; their listeners request again when they arrive.
			publish(gen, computing);
			return;
		}
		if (!previous.isPresent())
		{
			// A new task: stop showing the old task's advice while this one is worked out.
			publish(gen, computing);
		}
		TaskAdvice advice;
		Inputs inputs;
		try
		{
			OwnedItems owned = itemsTracker.getOwnedItems();
			AdviceOptions options = AdviceOptionsFactory.from(config, profile.get(), data.get());
			inputs = new Inputs(data.get(), task.get().toBuilder().remaining(0).build(), profile.get(), owned,
				options);
			if (previous.isPresent() && inputs.equals(lastInputs))
			{
				// Only the remaining count changed (a kill): the advice is the same apart from its header.
				lastAdvice = previous.get().toBuilder()
					.header(previous.get().getHeader().withRemaining(task.get().getRemaining())).build();
				publish(gen, AdviceUpdate.ready(lastAdvice));
				return;
			}
			advice = service(data.get()).build(task.get(), profile.get(), owned, options,
				() -> gen != generation.get());
		}
		catch (CancellationException e)
		{
			return;
		}
		catch (RuntimeException e)
		{
			logFailureOnce(task.get(), e);
			lastAdvice = null;
			lastInputs = null;
			publish(gen, AdviceUpdate.of(AdviceUpdate.Status.FAILED));
			return;
		}
		loggedFailure = null;
		lastAdvice = advice;
		lastInputs = inputs;
		publish(gen, AdviceUpdate.ready(advice));
	}

	private void publish(long gen, AdviceUpdate update)
	{
		synchronized (publishLock)
		{
			// Without the lock, a result could pass this check just before stop() and reach the plugin after it.
			if (gen == generation.get())
			{
				sink.accept(update);
			}
		}
	}

	private void logFailureOnce(SlayerTask task, RuntimeException e)
	{
		String key = task.getKey() + " " + e.getClass().getName() + " " + e.getMessage();
		if (key.equals(loggedFailure))
		{
			log.debug("advice for {} failed again: {}", task.getName(), e.toString());
			return;
		}
		loggedFailure = key;
		log.warn("Slayer Briefing could not build advice for {}", task.getName(), e);
	}

	private AdviceService service(GameData data)
	{
		// Reused while the data instance is the same: the service owns the optimiser's and advisor's indexes.
		if (service == null || serviceData != data)
		{
			service = new AdviceService(data);
			serviceData = data;
		}
		return service;
	}

	/** Everything advice is built from. GameData compares by identity (loaded once). */
	@Value
	private static class Inputs
	{
		GameData data;
		SlayerTask task;
		PlayerProfile profile;
		OwnedItems owned;
		AdviceOptions options;
	}
}
