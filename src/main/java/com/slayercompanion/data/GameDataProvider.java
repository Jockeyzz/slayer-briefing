package com.slayercompanion.data;

import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * Holds the loaded {@link GameData}. Loading runs once, off the client thread and EDT, because it takes longer than
 * a frame. If the bundled data is broken, the failure is logged and {@link #get()} stays empty,
 * so advice is switched off instead of the client crashing.
 */
@Slf4j
@Singleton
public class GameDataProvider
{
	/** States of the load, for the UI to say "loading" or "data failed to load". */
	public enum Status
	{
		NOT_STARTED,
		LOADING,
		LOADED,
		FAILED,
	}

	private final GameDataLoader loader;
	private final AtomicBoolean started = new AtomicBoolean();
	private volatile GameData data;
	private volatile Status status = Status.NOT_STARTED;

	@Inject
	public GameDataProvider(GameDataLoader loader)
	{
		this.loader = loader;
	}

	/**
	 * Starts loading on the executor; later calls do nothing.
	 *
	 * @param onLoaded run on the executor thread after a successful load
	 */
	public void loadAsync(Executor executor, Runnable onLoaded)
	{
		loadAsync(executor, onLoaded, () ->
		{
		});
	}

	/**
	 * Starts loading on the executor; later calls do nothing.
	 *
	 * @param onLoaded run on the executor thread after a successful load
	 * @param onFailed run on the executor thread after a failed load (already logged), so the UI can say so
	 */
	public void loadAsync(Executor executor, Runnable onLoaded, Runnable onFailed)
	{
		if (!started.compareAndSet(false, true))
		{
			return;
		}
		status = Status.LOADING;
		executor.execute(() ->
		{
			if (loadNow())
			{
				onLoaded.run();
			}
			else
			{
				onFailed.run();
			}
		});
	}

	private boolean loadNow()
	{
		long start = System.nanoTime();
		try
		{
			data = loader.load();
			status = Status.LOADED;
			log.debug("Slayer Briefing data loaded in {} ms", (System.nanoTime() - start) / 1_000_000);
			return true;
		}
		catch (RuntimeException e)
		{
			status = Status.FAILED;
			log.error("Slayer Briefing could not load its bundled data; advice is disabled", e);
			return false;
		}
	}

	/** The data, once loaded successfully. */
	public Optional<GameData> get()
	{
		return Optional.ofNullable(data);
	}

	public Status getStatus()
	{
		return status;
	}
}
