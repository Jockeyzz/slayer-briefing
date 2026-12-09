package com.slayercompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.items.OwnedItemsTracker;
import com.slayercompanion.player.PlayerProfileReader;
import com.slayercompanion.task.SlayerTask;
import com.slayercompanion.task.SlayerTaskTracker;
import com.slayercompanion.task.TaskState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.junit.After;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;

/** The updater on a hand-run executor: every scheduled computation waits in {@link #queue} until {@link #run}. */
public class AdviceUpdaterTest
{
	private final GameData data = TestGameData.get();
	private final Archetype mid = Archetypes.midMain();
	private final GameDataProvider dataProvider = mock(GameDataProvider.class);
	private final SlayerTaskTracker taskTracker = mock(SlayerTaskTracker.class);
	private final OwnedItemsTracker itemsTracker = mock(OwnedItemsTracker.class);
	private final PlayerProfileReader profileReader = mock(PlayerProfileReader.class);
	private final ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
	private final SlayerCompanionConfig config = mock(SlayerCompanionConfig.class, CALLS_REAL_METHODS);
	private final Deque<Runnable> queue = new ArrayDeque<>();
	private final List<Long> delays = new ArrayList<>();
	private final List<AdviceUpdate> published = new ArrayList<>();
	private final AdviceUpdater updater = new AdviceUpdater(dataProvider, taskTracker, itemsTracker, profileReader,
		executor, config);
	private final Logger logger = (Logger) LoggerFactory.getLogger(AdviceUpdater.class);
	private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

	public AdviceUpdaterTest()
	{
		when(dataProvider.get()).thenReturn(Optional.of(data));
		when(dataProvider.getStatus()).thenReturn(GameDataProvider.Status.LOADED);
		when(itemsTracker.getOwnedItems()).thenReturn(mid.getItems());
		when(profileReader.getProfile()).thenReturn(Optional.of(mid.getProfile()));
		when(taskTracker.getState()).thenReturn(TaskState.NO_TASK);
		doAnswer(inv ->
		{
			delays.add(inv.<Long>getArgument(1));
			assertEquals(TimeUnit.MILLISECONDS, inv.getArgument(2));
			queue.add(inv.getArgument(0));
			return null;
		}).when(executor).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
		doAnswer(inv -> queue.add(inv.getArgument(0))).when(executor).execute(any(Runnable.class));
		logs.start();
		logger.addAppender(logs);
	}

	@After
	public void detachLog()
	{
		logger.detachAppender(logs);
	}

	private void run()
	{
		Runnable r;
		while ((r = queue.poll()) != null)
		{
			r.run();
		}
	}

	private SlayerTask task(String name, int remaining)
	{
		return AdviceFixtures.assigned(data.tasks().stream().filter(t -> t.getName().equals(name)).findFirst().get())
			.toBuilder().remaining(remaining).build();
	}

	private void assign(SlayerTask task)
	{
		when(taskTracker.getState()).thenReturn(TaskState.active(task));
	}

	private AdviceUpdate last()
	{
		return published.get(published.size() - 1);
	}

	private List<AdviceUpdate.Status> statuses()
	{
		return published.stream().map(AdviceUpdate::getStatus).collect(Collectors.toList());
	}

	@Test
	public void newTaskGoesThroughComputingWithoutOldAdviceThenReady()
	{
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		assertTrue("debounced: nothing until the executor runs", published.isEmpty());
		run();
		assertEquals(listOf(AdviceUpdate.Status.COMPUTING, AdviceUpdate.Status.READY), statuses());
		assertFalse(published.get(0).getAdvice().isPresent());
		assertEquals("Hill Giants", last().getAdvice().get().getHeader().getTaskName());

		assign(task("Moss Giants", 40));
		updater.requestUpdate();
		run();
		AdviceUpdate computing = published.get(published.size() - 2);
		assertEquals(AdviceUpdate.Status.COMPUTING, computing.getStatus());
		assertFalse("the previous task's advice is not shown for the new task", computing.getAdvice().isPresent());
		assertEquals("Moss Giants", last().getAdvice().get().getHeader().getTaskName());
	}

	@Test
	public void killsOnTheSameTaskKeepTheAdviceWithoutAComputingStep()
	{
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		run();
		int before = published.size();
		assign(task("Hill Giants", 49));
		updater.requestUpdate();
		run();
		assertEquals("one READY, no COMPUTING flicker", before + 1, published.size());
		assertEquals(49, last().getAdvice().get().getHeader().getRemaining());
	}

	@Test
	public void burstOfRequestsComputesOnceAndSupersededResultsAreDropped()
	{
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		for (int i = 0; i < 10; i++)
		{
			updater.requestUpdate();
		}
		assertEquals(11, queue.size());
		run();
		assertEquals("only the newest request publishes", listOf(AdviceUpdate.Status.COMPUTING,
			AdviceUpdate.Status.READY), statuses());
	}

	@Test
	public void computationInFlightIsCancelledByANewerRequest()
	{
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		// A request arriving while the first computation reads its inputs supersedes it.
		boolean[] interrupted = {false};
		when(itemsTracker.getOwnedItems()).thenAnswer(i ->
		{
			if (!interrupted[0])
			{
				interrupted[0] = true;
				updater.requestUpdate();
			}
			return mid.getItems();
		});
		queue.poll().run();
		assertTrue("superseded computation publishes no advice", published.stream()
			.noneMatch(u -> u.getStatus() == AdviceUpdate.Status.READY));
		run();
		assertEquals(AdviceUpdate.Status.READY, last().getStatus());
	}

	@Test
	public void taskFinishedMidSessionGoesIdle()
	{
		assign(task("Hill Giants", 1));
		updater.start(published::add);
		run();
		when(taskTracker.getState()).thenReturn(TaskState.NO_TASK);
		updater.requestUpdate();
		run();
		assertEquals(AdviceUpdate.IDLE, last());
	}

	@Test
	public void loggedOutNeverBuildsAdvice()
	{
		when(taskTracker.getState()).thenReturn(TaskState.LOGGED_OUT);
		when(profileReader.getProfile()).thenReturn(Optional.empty());
		updater.start(published::add);
		run();
		for (int i = 0; i < 5; i++)
		{
			updater.requestUpdate();
			run();
		}
		assertTrue(published.stream().allMatch(AdviceUpdate.IDLE::equals));
		verify(itemsTracker, org.mockito.Mockito.never()).getOwnedItems();
	}

	@Test
	public void profileNotYetLoadedAtLoginWaitsThenComputes()
	{
		when(profileReader.getProfile()).thenReturn(Optional.empty());
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		run();
		assertEquals(listOf(AdviceUpdate.Status.COMPUTING), statuses());
		when(profileReader.getProfile()).thenReturn(Optional.of(mid.getProfile()));
		updater.requestUpdate();
		run();
		assertEquals(AdviceUpdate.Status.READY, last().getStatus());
	}

	@Test
	public void dataFailedToLoadIsReportedEvenWithoutATask()
	{
		when(dataProvider.get()).thenReturn(Optional.empty());
		when(dataProvider.getStatus()).thenReturn(GameDataProvider.Status.FAILED);
		when(taskTracker.getState()).thenReturn(TaskState.LOGGED_OUT);
		updater.start(published::add);
		run();
		assertEquals(listOf(AdviceUpdate.Status.DATA_FAILED), statuses());
	}

	@Test
	public void dataStillLoadingIsComputing()
	{
		when(dataProvider.get()).thenReturn(Optional.empty());
		when(dataProvider.getStatus()).thenReturn(GameDataProvider.Status.LOADING);
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		run();
		assertEquals(listOf(AdviceUpdate.Status.COMPUTING), statuses());
	}

	@Test
	public void failureIsPublishedAndLoggedOnce()
	{
		assign(task("Hill Giants", 50));
		when(itemsTracker.getOwnedItems()).thenThrow(new IllegalStateException("broken"));
		updater.start(published::add);
		run();
		for (int i = 0; i < 3; i++)
		{
			updater.requestUpdate();
			run();
		}
		assertEquals(AdviceUpdate.Status.FAILED, last().getStatus());
		assertFalse(last().getAdvice().isPresent());
		long warnings = logs.list.stream().filter(e -> e.getLevel() == Level.WARN).count();
		assertEquals("logged once, not per retry", 1, warnings);
		assertTrue("nothing retries by itself", queue.isEmpty());
	}

	@Test
	public void stopUnregistersPublishesIdleAndIgnoresLaterRequests()
	{
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		run();
		updater.requestUpdate();
		updater.stop();
		verify(taskTracker).removeListener(any());
		verify(itemsTracker).removeListener(any());
		verify(profileReader).removeListener(any());
		assertEquals(AdviceUpdate.IDLE, last());
		int before = published.size();
		run();
		updater.requestUpdate();
		run();
		assertEquals("nothing after stop", before, published.size());
	}

	@Test
	public void aKillReusesTheAdviceAndOnlyUpdatesTheCount()
	{
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		run();
		TaskAdvice first = last().getAdvice().get();
		assign(task("Hill Giants", 49));
		updater.requestUpdate();
		run();
		TaskAdvice second = last().getAdvice().get();
		assertEquals(AdviceUpdate.Status.READY, last().getStatus());
		assertEquals(49, second.getHeader().getRemaining());
		// The same gear object: nothing was rebuilt for a count change.
		assertSame(first.getGear().get(), second.getGear().get());
		assertEquals(first, second.toBuilder().header(first.getHeader()).build());

		// Anything else that changes (here the player's items) still rebuilds.
		when(itemsTracker.getOwnedItems()).thenReturn(Archetypes.maxedMain().getItems());
		updater.requestUpdate();
		run();
		assertNotSame(first.getGear().get(), last().getAdvice().get().getGear().get());
	}

	@Test
	@SuppressWarnings("unchecked")
	public void quantityOnlyItemChangesWaitButNewItemsUpdateAtOnce()
	{
		assign(task("Hill Giants", 50));
		ArgumentCaptor<Consumer<OwnedItems>> listener = ArgumentCaptor.forClass(Consumer.class);
		updater.start(published::add);
		verify(itemsTracker).addListener(listener.capture());
		run();
		OwnedItems items = mid.getItems();
		listener.getValue().accept(items);
		delays.clear();
		run();

		// The same items in different amounts (ammo fired, runes cast): one deferred update, however many changes.
		OwnedItems.Builder fewer = OwnedItems.builder();
		for (ItemStorage storage : ItemStorage.values())
		{
			if (items.isSeen(storage))
			{
				fewer.seen(storage);
				items.contents(storage).forEach((id, qty) -> fewer.add(storage, id, Math.max(1, qty - 1)));
			}
		}
		items.getBankCapturedAt().ifPresent(fewer::bankCapturedAt);
		for (int i = 0; i < 5; i++)
		{
			listener.getValue().accept(fewer.build());
		}
		assertEquals(Collections.singletonList(AdviceUpdater.QUANTITY_UPDATE_MS), delays);
		run();
		assertEquals("the deferred update ran as a normal one", AdviceUpdater.DEBOUNCE_MS,
			delays.get(delays.size() - 1).longValue());

		// A new item is shown at once.
		delays.clear();
		listener.getValue().accept(Archetypes.maxedMain().getItems());
		assertEquals(Collections.singletonList(AdviceUpdater.DEBOUNCE_MS), delays);
	}

	@Test
	public void configIsReadForEveryComputation()
	{
		assign(task("Hill Giants", 50));
		updater.start(published::add);
		run();
		assertFalse(last().getAdvice().get().isIronman());
		when(config.ironmanMode()).thenReturn(com.slayercompanion.advice.IronmanMode.ON);
		updater.requestUpdate();
		run();
		assertTrue(last().getAdvice().get().isIronman());
	}

	private static List<AdviceUpdate.Status> listOf(AdviceUpdate.Status... statuses)
	{
		return java.util.Arrays.asList(statuses);
	}
}
