package com.slayercompanion.advice;

import com.slayercompanion.advice.InventoryItem.Category;
import com.slayercompanion.advice.InventoryItem.Ownership;
import com.slayercompanion.advice.TaskItemStatus.Status;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.gear.StyleLoadout;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.requirement.RequirementContext;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementStatus;
import com.slayercompanion.task.SlayerTask;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Layer 5 sweep (TESTING.md): every archetype against every holdable task, in normal and ironman mode, with cannon
 * and bursting requested. Asserts the sweep invariants on each {@link TaskAdvice}. Runtime is printed.
 */
public class AdviceSweepTest
{
	/** One advice must not take longer than this (the optimiser alone is budgeted 500 ms). */
	private static final long BUDGET_MS = 1000;

	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);

	@Test
	public void everyArchetypeEveryTask()
	{
		List<String> failures = new ArrayList<>();
		long start = System.nanoTime();
		long worst = 0;
		String worstCase = "";
		int count = 0;
		for (Archetype a : Archetypes.all())
		{
			for (boolean ironman : new boolean[]{false, true})
			{
				AdviceOptions options = AdviceOptions.builder().ironman(ironman).cannon(true).bursting(true).build();
				for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
				{
					SlayerTask task = AdviceFixtures.assigned(def);
					String where = a.getName() + (ironman ? " (ironman) " : " ") + def.getKey() + " " + def.getName();
					long t0 = System.nanoTime();
					TaskAdvice advice = service.build(task, a.getProfile(), a.getItems(), options);
					long ms = (System.nanoTime() - t0) / 1_000_000;
					if (ms > worst)
					{
						worst = ms;
						worstCase = where;
					}
					count++;
					if (ms > BUDGET_MS)
					{
						failures.add(where + ": took " + ms + " ms");
					}
					check(data, where, task, a, options, advice, failures);
				}
			}
		}
		System.out.printf(Locale.ROOT, "advice sweep: %d advices in %d ms, worst %d ms (%s)%n", count,
			(System.nanoTime() - start) / 1_000_000, worst, worstCase);
		assertTrue(failures.size() + " invariant failures, first: " + failures.subList(0, Math.min(15,
			failures.size())), failures.isEmpty());
	}

	/** The sweep invariants (TESTING.md layer 5) for one advice; also used by {@link AdviceFuzzTest}. */
	static void check(GameData data, String where, SlayerTask task, Archetype a, AdviceOptions options,
		TaskAdvice advice, List<String> failures)
	{
		RequirementContext ctx = new RequirementContext(a.getProfile(), a.getItems(), options.getAssumptions(),
			data.runeSupply());
		// Rendered fields are present or explained.
		expect(failures, where, "header name", !advice.getHeader().getTaskName().isEmpty());
		expect(failures, where, "monster or NO_MONSTER", advice.getMonster().isPresent()
			|| advice.hasWarning(AdviceWarning.Kind.NO_MONSTER));
		expect(failures, where, "threat/weakness/gear with the monster", advice.getMonster().isPresent()
			== (advice.getThreat().isPresent() && advice.getWeakness().isPresent() && advice.getGear().isPresent()));
		advice.getThreat().ifPresent(t -> expect(failures, where, "max hit text", !t.getMaxHit().isEmpty()));

		// Gear: owned, wearable, best >= alternatives, > 0 unless explained, mandatory worn items in it.
		advice.getGear().ifPresent(g ->
		{
			double bestDps = g.best().map(b -> b.getDps().getDps()).orElse(0.0);
			expect(failures, where, "loadout or NO_LOADOUT", g.best().isPresent()
				|| advice.hasWarning(AdviceWarning.Kind.NO_LOADOUT));
			for (StyleLoadout s : g.getResult().getByStyle().values())
			{
				expect(failures, where, "best >= " + s.getDps().getCombatStyle(), bestDps >= s.getDps().getDps());
				for (EquipmentItem item : s.getLoadout().getItems().values())
				{
					// Charged items are owned as another record that maps to this one (charged glory).
					expect(failures, where, "owns " + item.getName(), a.getItems().owns(item.getId())
						|| a.getItems().itemIds().stream().anyMatch(id -> data.equipment(id)
						.map(e -> e.getCanonicalId() == item.getId()).orElse(false)));
					// "Unconfirmed requirements" on: items whose wear requirements are unknown may be offered,
					// but never one whose known requirements fail.
					boolean wearable = item.getRequirements().isKnown()
						? RequirementEvaluator.all(item.getRequirements().get(), ctx).isMet()
						|| options.getGear().isIncludeUnconfirmedRequirements()
						&& RequirementEvaluator.all(item.getRequirements().get(), ctx).getStatus() != RequirementStatus.UNMET
						: options.getGear().isIncludeUnconfirmedRequirements();
					expect(failures, where, "can wear " + item.getName(), wearable);
				}
				s.getLoadout().getSpell().ifPresent(sp -> expect(failures, where, "no multi-target spell in ironman "
					+ sp.getName(), !options.isIronman() || !sp.isMultiTarget()));
			}
			g.best().ifPresent(b -> expect(failures, where, "best DPS > 0", b.getDps().getDps() > 0));
			for (TaskItemStatus st : advice.getTaskItems())
			{
				if (st.getStatus() == Status.WORN && g.best().isPresent())
				{
					expect(failures, where, st.getItem().getLabel() + " worn", g.best().get().getLoadout().getItems()
						.values().stream().anyMatch(i -> st.getItem().getWornItemIds().contains(i.getId())));
				}
				if (st.getStatus() == Status.MISSING && st.getItem().isMandatory()
					&& st.getItem().getRole() != TaskItem.Role.WEAPON)
				{
					expect(failures, where, "warning for missing " + st.getItem().getLabel(),
						advice.hasWarning(AdviceWarning.Kind.MANDATORY_ITEM_MISSING));
				}
			}
		});

		// Location: given unless explained; never one whose own requirements fail; Konar's area; Krystilia.
		advice.getLocation().ifPresent(l ->
		{
			expect(failures, where, "location or NO_LOCATION", l.getChosen().isPresent()
				|| advice.hasWarning(AdviceWarning.Kind.NO_LOCATION));
			l.getChosen().ifPresent(o ->
			{
				expect(failures, where, "location requirements not failed",
					RequirementEvaluator.all(o.getLocation().getRequirements(), ctx).getStatus() != RequirementStatus.UNMET);
				expect(failures, where, "reach explained", o.getReach() == LocationOption.Reach.REACHABLE
					|| !l.getCaveats().isEmpty());
				task.getKonarAreaId().ifPresent(area -> expect(failures, where, "Konar area",
					o.getLocation().getKonarAreaId().isPresent() && o.getLocation().getKonarAreaId().getAsInt() == area));
				boolean krystilia = task.getMaster().map(m -> m == SlayerMaster.KRYSTILIA).orElse(false);
				expect(failures, where, "Wilderness rule", krystilia ? o.getLocation().isWilderness()
					: !o.getLocation().isWilderness() || options.isAllowWilderness());
			});
			l.getRoute().ifPresent(r -> expect(failures, where, "route usable",
				r.getAccess().getStatus() != RequirementStatus.UNMET));
			expect(failures, where, "no cannon/burst in ironman", !options.isIronman()
				|| (!l.isCannonSuggested() && !l.isBurstSuggested()));
		});

		// Inventory: labelled, ownership consistent, missing mandatory items listed, no cannon/burst in ironman.
		for (InventoryItem i : advice.getInventory())
		{
			expect(failures, where, "inventory label", !i.getLabel().isEmpty() && !i.getReason().isEmpty());
			expect(failures, where, i.getLabel() + " ownership", (i.getOwnership() == Ownership.OWNED)
				== i.getOwnedItemId().isPresent());
			expect(failures, where, i.getLabel() + " in ironman", !options.isIronman()
				|| (i.getCategory() != Category.CANNON && i.getCategory() != Category.BURST));
		}
		for (TaskItemStatus st : advice.getTaskItems())
		{
			if (st.isMissing() && st.getItem().isMandatory() && st.getItem().getRole() != TaskItem.Role.WEAPON)
			{
				expect(failures, where, "missing " + st.getItem().getLabel() + " listed", advice.getInventory().stream()
					.anyMatch(i -> i.getLabel().equals(st.getItem().getLabel()) && i.getOwnership() == Ownership.MISSING
						&& i.isMandatory()));
			}
		}
		expect(failures, where, "bank warning", advice.hasWarning(AdviceWarning.Kind.BANK_NEVER_SCANNED)
			!= a.getItems().isBankKnown());
	}

	private static void expect(List<String> failures, String where, String what, boolean ok)
	{
		if (!ok)
		{
			failures.add(where + ": " + what);
		}
	}

	/**
	 * Jagex's rules forbid indicating which prayer to use, so nothing reachable from {@link TaskAdvice}
	 * in the advice package may even have a prayer field. (Assumed prayers for the DPS calculation live in
	 * {@code CombatAssumptions}, an input shown as an assumption, outside this package.)
	 */
	@Test
	public void adviceHasNoPrayerField()
	{
		Set<Class<?>> seen = new HashSet<>();
		Deque<Class<?>> todo = new ArrayDeque<>();
		todo.add(TaskAdvice.class);
		while (!todo.isEmpty())
		{
			Class<?> c = todo.pop();
			if (!seen.add(c) || c.getPackage() == null
				|| !c.getPackage().getName().equals(TaskAdvice.class.getPackage().getName()))
			{
				continue;
			}
			for (Field f : c.getDeclaredFields())
			{
				if (Modifier.isStatic(f.getModifiers()))
				{
					continue;
				}
				assertFalse(c.getSimpleName() + "." + f.getName(), f.getName().toLowerCase(Locale.ROOT).contains("prayer"));
				todo.add(f.getType());
				for (java.lang.reflect.Type t : typeArguments(f.getGenericType()))
				{
					if (t instanceof Class)
					{
						todo.add((Class<?>) t);
					}
				}
			}
		}
		assertTrue("walked the advice types", seen.contains(ThreatSummary.class) && seen.contains(InventoryItem.class));
	}

	private static List<java.lang.reflect.Type> typeArguments(java.lang.reflect.Type t)
	{
		List<java.lang.reflect.Type> out = new ArrayList<>();
		if (t instanceof java.lang.reflect.ParameterizedType)
		{
			for (java.lang.reflect.Type arg : ((java.lang.reflect.ParameterizedType) t).getActualTypeArguments())
			{
				out.add(arg);
				out.addAll(typeArguments(arg));
			}
		}
		return out;
	}

	/** Ironman mode resolved from the account type, unless forced. */
	@Test
	public void ironmanModeResolution()
	{
		assertTrue(IronmanMode.AUTO.resolve(com.slayercompanion.player.AccountType.HARDCORE_IRONMAN));
		assertFalse(IronmanMode.AUTO.resolve(com.slayercompanion.player.AccountType.NORMAL));
		assertTrue(IronmanMode.ON.resolve(com.slayercompanion.player.AccountType.NORMAL));
		assertFalse(IronmanMode.OFF.resolve(com.slayercompanion.player.AccountType.IRONMAN));
		assertEquals(false, AdviceOptions.builder().ironman(true).cannon(true).build().isCannonAllowed());
		assertEquals(false, AdviceOptions.builder().ironman(true).bursting(true).build().isBurstingAllowed());
	}
}
