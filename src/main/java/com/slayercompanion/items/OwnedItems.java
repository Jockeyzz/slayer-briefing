package com.slayercompanion.items;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * Items the player owns, per storage, as canonical item ids (noted and placeholder ids already resolved) with
 * quantities. Immutable snapshot for the pure core.
 */
@EqualsAndHashCode
@ToString
public final class OwnedItems
{
	private static final OwnedItems EMPTY = new OwnedItems(ImmutableMap.of(), ImmutableMap.of(), null);

	private final ImmutableMap<ItemStorage, ImmutableMap<Integer, Integer>> contents;
	/**
	 * Totals over all storages by the id the game reported (after noted/placeholder resolution only). Stat
	 * canonicalisation merges items that differ in use, not in stats: a charged glory becomes the uncharged one.
	 */
	private final ImmutableMap<Integer, Long> heldAs;
	private final Instant bankCapturedAt;

	private OwnedItems(ImmutableMap<ItemStorage, ImmutableMap<Integer, Integer>> contents,
		ImmutableMap<Integer, Long> heldAs, Instant bankCapturedAt)
	{
		this.contents = contents;
		this.heldAs = heldAs;
		this.bankCapturedAt = bankCapturedAt;
	}

	public static OwnedItems empty()
	{
		return EMPTY;
	}

	public static Builder builder()
	{
		return new Builder();
	}

	/** Quantity of one item id summed over all storages. */
	public long quantity(int itemId)
	{
		return quantity(itemId, contents.keySet());
	}

	/** Quantity of one item id summed over the given storages. */
	public long quantity(int itemId, Set<ItemStorage> storages)
	{
		long total = 0;
		for (ItemStorage storage : storages)
		{
			ImmutableMap<Integer, Integer> items = contents.get(storage);
			if (items != null)
			{
				total += items.getOrDefault(itemId, 0);
			}
		}
		return total;
	}

	/**
	 * Quantity held of exactly this game item id, over all storages, before stat canonicalisation. For item
	 * requirements, where the exact item matters (a teleport needs a charged amulet, not one with equal stats).
	 */
	public long heldQuantity(int gameItemId)
	{
		return heldAs.getOrDefault(gameItemId, 0L);
	}

	public boolean owns(int itemId)
	{
		return quantity(itemId) > 0;
	}

	/** Whether any of the ids is owned in any storage. */
	public boolean ownsAny(Iterable<Integer> itemIds)
	{
		for (int id : itemIds)
		{
			if (owns(id))
			{
				return true;
			}
		}
		return false;
	}

	/** The storages holding a positive quantity of the item; empty if not owned. */
	public ImmutableSet<ItemStorage> storagesOf(int itemId)
	{
		ImmutableSet.Builder<ItemStorage> out = ImmutableSet.builder();
		contents.forEach((storage, items) ->
		{
			if (items.getOrDefault(itemId, 0) > 0)
			{
				out.add(storage);
			}
		});
		return out.build();
	}

	/** Every item id with a positive quantity in any storage. */
	public ImmutableSet<Integer> itemIds()
	{
		ImmutableSet.Builder<Integer> ids = ImmutableSet.builder();
		for (ImmutableMap<Integer, Integer> items : contents.values())
		{
			ids.addAll(items.keySet());
		}
		return ids.build();
	}

	/** Items in one storage; empty if the storage was never seen. */
	public ImmutableMap<Integer, Integer> contents(ItemStorage storage)
	{
		return contents.getOrDefault(storage, ImmutableMap.of());
	}

	/** Whether the storage was read at all (it may be empty). */
	public boolean isSeen(ItemStorage storage)
	{
		return contents.containsKey(storage);
	}

	/** Whether a bank snapshot exists at all ("open your bank once" otherwise). */
	public boolean isBankKnown()
	{
		return contents.containsKey(ItemStorage.BANK);
	}

	/** When the bank snapshot was taken, if known. */
	public Optional<Instant> getBankCapturedAt()
	{
		return Optional.ofNullable(bankCapturedAt);
	}

	public static final class Builder
	{
		private final Map<ItemStorage, Map<Integer, Integer>> contents = new EnumMap<>(ItemStorage.class);
		private final Map<Integer, Long> heldAs = new HashMap<>();
		private Instant bankCapturedAt;

		private Builder()
		{
		}

		/** Adds a quantity of an item whose game id is its stat id; non-positive quantities are ignored. */
		public Builder add(ItemStorage storage, int itemId, int quantity)
		{
			return add(storage, itemId, itemId, quantity);
		}

		/**
		 * Adds a quantity under its stat-canonical id, remembering the game id it was held as. Non-positive
		 * quantities are ignored (bank placeholders).
		 */
		public Builder add(ItemStorage storage, int statItemId, int gameItemId, int quantity)
		{
			Map<Integer, Integer> items = contents.computeIfAbsent(storage, s -> new HashMap<>());
			if (quantity > 0)
			{
				items.merge(statItemId, quantity, (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
				heldAs.merge(gameItemId, (long) quantity, Long::sum);
			}
			return this;
		}

		/** Marks a storage as seen even if it holds nothing (an empty bank is still a known bank). */
		public Builder seen(ItemStorage storage)
		{
			contents.computeIfAbsent(storage, s -> new HashMap<>());
			return this;
		}

		public Builder bankCapturedAt(Instant time)
		{
			this.bankCapturedAt = time;
			return this;
		}

		public OwnedItems build()
		{
			ImmutableMap.Builder<ItemStorage, ImmutableMap<Integer, Integer>> out = ImmutableMap.builder();
			for (Map.Entry<ItemStorage, Map<Integer, Integer>> e : contents.entrySet())
			{
				out.put(e.getKey(), ImmutableMap.copyOf(e.getValue()));
			}
			return new OwnedItems(out.build(), ImmutableMap.copyOf(heldAs), bankCapturedAt);
		}
	}
}
