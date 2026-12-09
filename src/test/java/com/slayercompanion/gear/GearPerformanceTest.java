package com.slayercompanion.gear;

import static org.junit.Assert.assertTrue;

import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.Test;

/**
 * Budget from docs/TESTING.md: the optimiser finishes in under 500 ms for maxed-main on any task. Measured on each
 * task's representative monster after a short warm-up. (A one-off run over all 1,371
 * monsters: worst 73 ms, mean 31 ms; too slow to repeat in every build.)
 */
public class GearPerformanceTest
{
	private static final long BUDGET_MS = 500;
	private static final long HOARDER_BUDGET_MS = 2000;

	@Test
	public void maxedMainWithinBudgetOnEveryTaskMonster()
	{
		GameData data = TestGameData.get();
		Archetype maxed = Archetypes.maxedMain();
		GearOptimizer optimizer = new GearOptimizer(data);
		Set<Monster> monsters = new LinkedHashSet<>();
		for (SlayerTaskDef task : data.tasks())
		{
			data.representative(task).ifPresent(monsters::add);
		}
		for (Monster m : monsters.stream().limit(20).toArray(Monster[]::new))
		{
			optimizer.optimise(GearRequest.builder().owned(maxed.getItems()).profile(maxed.getProfile()).monster(m)
				.build());
		}
		long worst = 0;
		String worstMonster = "";
		long total = 0;
		for (Monster m : monsters)
		{
			long start = System.nanoTime();
			optimizer.optimise(GearRequest.builder().owned(maxed.getItems()).profile(maxed.getProfile()).monster(m)
				.build());
			long ms = (System.nanoTime() - start) / 1_000_000;
			total += ms;
			if (ms > worst)
			{
				worst = ms;
				worstMonster = m.getKey();
			}
		}
		System.out.println("gear optimiser, maxed-main, " + monsters.size() + " monsters: worst " + worst + " ms ("
			+ worstMonster + "), mean " + total / monsters.size() + " ms");
		assertTrue("worst " + worst + " ms on " + worstMonster, worst < BUDGET_MS);
	}

	/**
	 * A hoarder's bank: 1,000 random equipment records (stat-distinct, so far more items than that in the game) on top
	 * of maxed-main's items. Its own budget, {@link #HOARDER_BUDGET_MS}: the 500 ms budget is for the archetypes. Before
	 * the large-bank pruning, a 2,000-record bank took 8-13 s per monster; now about 4 s, and 1,000 records under 1 s.
	 */
	@Test
	public void hoarderBankWithinBudget()
	{
		GameData data = TestGameData.get();
		Archetype maxed = Archetypes.maxedMain();
		List<EquipmentItem> all = new ArrayList<>(data.items());
		Collections.shuffle(all, new Random(18));
		OwnedItems.Builder bank = OwnedItems.builder();
		maxed.getItems().itemIds().forEach(id -> maxed.getItems().storagesOf(id).forEach(
			st -> bank.add(st, id, maxed.getItems().contents(st).get(id))));
		all.stream().limit(1000).forEach(i -> bank.add(ItemStorage.BANK, i.getCanonicalId(), 5000));
		OwnedItems owned = bank.build();
		GearOptimizer optimizer = new GearOptimizer(data);
		List<Monster> monsters = new ArrayList<>();
		for (SlayerTaskDef task : data.tasks())
		{
			data.representative(task).ifPresent(monsters::add);
		}
		Monster warm = monsters.get(0);
		optimizer.optimise(GearRequest.builder().owned(owned).profile(maxed.getProfile()).monster(warm).build());
		long worst = 0;
		String worstMonster = "";
		for (Monster m : monsters.subList(0, Math.min(25, monsters.size())))
		{
			long start = System.nanoTime();
			optimizer.optimise(GearRequest.builder().owned(owned).profile(maxed.getProfile()).monster(m).build());
			long ms = (System.nanoTime() - start) / 1_000_000;
			if (ms > worst)
			{
				worst = ms;
				worstMonster = m.getKey();
			}
		}
		System.out.println("gear optimiser, maxed-main + 1,000 bank records: worst " + worst + " ms (" + worstMonster
			+ ")");
		assertTrue("worst " + worst + " ms on " + worstMonster, worst < HOARDER_BUDGET_MS);
	}
}
