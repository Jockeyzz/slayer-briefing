package com.slayercompanion.items;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;

/**
 * Tracks what the player owns: inventory, worn equipment and rune pouch live, the bank from the last time it was
 * open (persisted per RuneScape profile by {@link BankStore}).
 *
 * <p>Register on the event bus. All game reads and all mutable state are on the client thread. Changes are
 * published at most once per game tick (the bank sends bursts of container events while it is open); the
 * persisted bank is written on the same tick. {@link #getOwnedItems()} may be read from any thread.</p>
 *
 * <p>Ids are kept as {@link ItemManager#canonicalize} returns them (noted → unnoted, placeholder → item, worn
 * variant → item) and only mapped to stat-bearing ids when a snapshot is built, so a data update never invalidates
 * a persisted bank.</p>
 */
@Slf4j
@Singleton
public class OwnedItemsTracker
{
	private static final int[] RUNE_POUCH_TYPES = {
		VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_TYPE_2, VarbitID.RUNE_POUCH_TYPE_3,
		VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_TYPE_6,
	};
	private static final int[] RUNE_POUCH_QUANTITIES = {
		VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_QUANTITY_2, VarbitID.RUNE_POUCH_QUANTITY_3,
		VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_QUANTITY_6,
	};
	private static final Set<Integer> RUNE_POUCH_VARBITS = Set.of(
		VarbitID.RUNE_POUCH_TYPE_1, VarbitID.RUNE_POUCH_TYPE_2, VarbitID.RUNE_POUCH_TYPE_3,
		VarbitID.RUNE_POUCH_TYPE_4, VarbitID.RUNE_POUCH_TYPE_5, VarbitID.RUNE_POUCH_TYPE_6,
		VarbitID.RUNE_POUCH_QUANTITY_1, VarbitID.RUNE_POUCH_QUANTITY_2, VarbitID.RUNE_POUCH_QUANTITY_3,
		VarbitID.RUNE_POUCH_QUANTITY_4, VarbitID.RUNE_POUCH_QUANTITY_5, VarbitID.RUNE_POUCH_QUANTITY_6);

	private final Client client;
	private final ClientThread clientThread;
	private final ItemManager itemManager;
	private final GameDataProvider dataProvider;
	private final BankStore bankStore;
	private final Clock clock;
	private final List<Consumer<OwnedItems>> listeners = new CopyOnWriteArrayList<>();
	private final AtomicBoolean refreshScheduled = new AtomicBoolean();

	private volatile OwnedItems ownedItems = OwnedItems.empty();

	// Client thread only. Null = not seen (logged out, or never opened and nothing persisted).
	private Map<Integer, Integer> inventory;
	private Map<Integer, Integer> worn;
	private Map<Integer, Integer> runePouch;
	private BankSnapshot bank;
	private boolean changed;
	private boolean bankUnsaved;

	@Inject
	public OwnedItemsTracker(Client client, ClientThread clientThread, ItemManager itemManager,
		GameDataProvider dataProvider, BankStore bankStore)
	{
		this(client, clientThread, itemManager, dataProvider, bankStore, Clock.systemUTC());
	}

	OwnedItemsTracker(Client client, ClientThread clientThread, ItemManager itemManager,
		GameDataProvider dataProvider, BankStore bankStore, Clock clock)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.itemManager = itemManager;
		this.dataProvider = dataProvider;
		this.bankStore = bankStore;
		this.clock = clock;
	}

	public OwnedItems getOwnedItems()
	{
		return ownedItems;
	}

	/** Called on the client thread with each new snapshot. */
	public void addListener(Consumer<OwnedItems> listener)
	{
		listeners.add(listener);
	}

	public void removeListener(Consumer<OwnedItems> listener)
	{
		listeners.remove(listener);
	}

	/** For leak tests: listeners currently registered. */
	@VisibleForTesting
	public int listenerCount()
	{
		return listeners.size();
	}

	/**
	 * Schedules a full read (containers, rune pouch, persisted bank) and an immediate publish; callable from any
	 * thread, e.g. on plugin start or when game data finishes loading.
	 */
	public void requestRefresh()
	{
		if (refreshScheduled.compareAndSet(false, true))
		{
			clientThread.invokeLater(() ->
			{
				refreshScheduled.set(false);
				if (client.getGameState() == GameState.LOGGED_IN)
				{
					readAll();
				}
				publishIfChanged(true);
			});
		}
	}

	/** Forgets everything without notifying or saving, for plugin shutdown. */
	public void reset()
	{
		clear();
		changed = false;
		ownedItems = OwnedItems.empty();
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		switch (event.getContainerId())
		{
			case InventoryID.INV:
				inventory = read(event.getItemContainer(), false);
				changed = true;
				break;
			case InventoryID.WORN:
				worn = read(event.getItemContainer(), false);
				changed = true;
				break;
			case InventoryID.BANK:
				bank = new BankSnapshot(clock.instant(), ImmutableMap.copyOf(read(event.getItemContainer(), true)));
				bankUnsaved = true;
				changed = true;
				break;
			default:
				break;
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (RUNE_POUCH_VARBITS.contains(event.getVarbitId()))
		{
			runePouch = readRunePouch();
			changed = true;
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (bankUnsaved)
		{
			bankUnsaved = false;
			bankStore.save(bank);
			log.debug("Bank snapshot saved ({} item ids)", bank.getItems().size());
		}
		publishIfChanged(false);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		switch (event.getGameState())
		{
			case LOGIN_SCREEN:
			case LOGIN_SCREEN_AUTHENTICATOR:
			case LOGGING_IN:
				// The next login may be another account.
				clear();
				publishIfChanged(true);
				break;
			case LOGGED_IN:
				requestRefresh();
				break;
			default:
				break;
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		// A capture not yet saved belongs to the previous profile; the store now points at the new one.
		bankUnsaved = false;
		bank = bankStore.load().orElse(null);
		changed = true;
		log.debug("RuneScape profile changed; persisted bank {}", bank == null ? "absent" : "loaded");
	}

	private void clear()
	{
		inventory = null;
		worn = null;
		runePouch = null;
		bank = null;
		bankUnsaved = false;
		changed = true;
	}

	private void readAll()
	{
		inventory = read(client.getItemContainer(InventoryID.INV), false);
		worn = read(client.getItemContainer(InventoryID.WORN), false);
		runePouch = readRunePouch();
		if (bank == null)
		{
			bank = bankStore.load().orElse(null);
		}
		changed = true;
	}

	/** Null for a container the client has not sent. */
	private Map<Integer, Integer> read(ItemContainer container, boolean isBank)
	{
		if (container == null)
		{
			return null;
		}
		Map<Integer, Integer> items = new HashMap<>();
		for (Item item : container.getItems())
		{
			// Bank placeholders have quantity 0; empty slots have id -1.
			if (item.getId() < 0 || item.getQuantity() <= 0 || (isBank && item.getId() == ItemID.BANK_FILLER))
			{
				continue;
			}
			items.merge(itemManager.canonicalize(item.getId()), item.getQuantity(), OwnedItemsTracker::addCapped);
		}
		return items;
	}

	private Map<Integer, Integer> readRunePouch()
	{
		EnumComposition runes = client.getEnum(EnumID.RUNEPOUCH_RUNE);
		Map<Integer, Integer> items = new HashMap<>();
		for (int i = 0; i < RUNE_POUCH_TYPES.length; i++)
		{
			int type = client.getVarbitValue(RUNE_POUCH_TYPES[i]);
			int quantity = client.getVarbitValue(RUNE_POUCH_QUANTITIES[i]);
			if (type <= 0 || quantity <= 0 || runes == null)
			{
				continue;
			}
			int itemId = runes.getIntValue(type);
			if (itemId > 0)
			{
				items.merge(itemId, quantity, OwnedItemsTracker::addCapped);
			}
		}
		return items;
	}

	private void publishIfChanged(boolean force)
	{
		if (!changed && !force)
		{
			return;
		}
		changed = false;
		OwnedItems next = snapshot(dataProvider.get());
		if (next.equals(ownedItems))
		{
			return;
		}
		ownedItems = next;
		log.debug("Owned items: {} inventory, {} worn, {} rune pouch, bank {}",
			next.contents(ItemStorage.INVENTORY).size(), next.contents(ItemStorage.WORN).size(),
			next.contents(ItemStorage.RUNE_POUCH).size(),
			next.isBankKnown() ? next.contents(ItemStorage.BANK).size() + " ids" : "unknown");
		for (Consumer<OwnedItems> listener : listeners)
		{
			listener.accept(next);
		}
	}

	private OwnedItems snapshot(Optional<GameData> data)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		addAll(b, ItemStorage.INVENTORY, inventory, data);
		addAll(b, ItemStorage.WORN, worn, data);
		addAll(b, ItemStorage.RUNE_POUCH, runePouch, data);
		if (bank != null)
		{
			addAll(b, ItemStorage.BANK, bank.getItems(), data);
			b.bankCapturedAt(bank.getCapturedAt());
		}
		return b.build();
	}

	private static void addAll(OwnedItems.Builder b, ItemStorage storage, Map<Integer, Integer> items,
		Optional<GameData> data)
	{
		if (items == null)
		{
			return;
		}
		b.seen(storage);
		items.forEach((id, qty) -> b.add(storage, statItemId(data, id), id, qty));
	}

	/**
	 * The stat-bearing id for an item: the canonical record of its stat-identical group in the equipment data
	 * (ornament kits, recolours, Soul Wars/arena copies, degraded Barrows). Charge states with different stats are
	 * separate records and stay apart; ids outside the equipment data (food, runes) are unchanged.
	 */
	static int statItemId(Optional<GameData> data, int itemId)
	{
		return data.flatMap(d -> d.equipment(itemId)).map(EquipmentItem::getCanonicalId).orElse(itemId);
	}

	private static int addCapped(int a, int b)
	{
		return (int) Math.min(Integer.MAX_VALUE, (long) a + b);
	}
}
