package com.slayercompanion.items;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.FakeClient;
import com.slayercompanion.fixtures.FakeRsProfileConfig;
import com.slayercompanion.fixtures.MutableClock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.GameState;
import net.runelite.client.game.ItemManager;

/**
 * An {@link OwnedItemsTracker} on a {@link FakeClient}, a fake RS-profile config and a hand-moved clock, recording
 * every notification. {@link ItemManager#canonicalize} is identity unless a test maps an id.
 */
final class ItemsHarness
{
	static final Instant START = Instant.parse("2026-12-08T12:00:00Z");

	final GameData data = TestGameData.get();
	final FakeClient fake = new FakeClient();
	final FakeRsProfileConfig config;
	final MutableClock clock = new MutableClock(START);
	final GameDataProvider provider = mock(GameDataProvider.class);
	final ItemManager itemManager = mock(ItemManager.class);
	final Map<Integer, Integer> canonical = new HashMap<>();
	final OwnedItemsTracker tracker;
	final List<OwnedItems> notifications = new ArrayList<>();

	ItemsHarness()
	{
		this(new FakeRsProfileConfig());
	}

	/** A harness on existing config storage: a client restart, or another session of the same user. */
	ItemsHarness(FakeRsProfileConfig config)
	{
		this.config = config;
		when(provider.get()).thenReturn(Optional.of(data));
		when(itemManager.canonicalize(anyInt())).thenAnswer(i -> canonical.getOrDefault(i.<Integer>getArgument(0),
			i.<Integer>getArgument(0)));
		tracker = new OwnedItemsTracker(fake.client(), fake.clientThread(), itemManager, provider,
			new BankStore(config.configManager()), clock);
		fake.register(tracker);
		tracker.addListener(notifications::add);
	}

	/** Login as the given profile, the way the client orders it: profile key, then LOGGED_IN, then a tick. */
	ItemsHarness login(String profileKey)
	{
		fake.setGameState(GameState.LOGGING_IN);
		config.switchProfile(fake, profileKey);
		fake.setGameState(GameState.LOGGED_IN);
		fake.runClientThread();
		fake.tick();
		return this;
	}

	void logout()
	{
		fake.clearContainers();
		fake.setGameState(GameState.LOGIN_SCREEN);
		config.switchProfile(fake, null);
		fake.runClientThread();
	}

	OwnedItems owned()
	{
		return tracker.getOwnedItems();
	}
}
