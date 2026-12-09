package com.slayercompanion.advice;

import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.Potion;
import com.slayercompanion.combat.Prayer;
import com.slayercompanion.data.DiaryRegion;
import com.slayercompanion.data.DiaryTier;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.SlayerTaskDef.MasterAssignment;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.data.TaskInfo;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.TravelMethod;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.SlayerUnlockRequirement;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.gear.GearOptions;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.AccountType;
import com.slayercompanion.player.Diary;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.task.SlayerTask;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import net.runelite.api.Experience;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Seeded fuzzing: random players (levels, quests, diaries, unlocks, spellbook, account type, owned items
 * in random storages) and random options against random tasks and masters, through {@link AdviceService}. Every
 * advice must satisfy the sweep invariants of {@link AdviceSweepTest} and nothing may throw.
 *
 * <p>The normal build runs {@value #DEFAULT_COUNT} cases. A large run: {@code ./gradlew test --tests '*AdviceFuzzTest'
 * -Dfuzz.count=20000 -Dfuzz.seed=1} (the test task forwards {@code fuzz.*}; {@code -Dfuzz.verbose=true} prints
 * the advice of each failing case).
 */
public class AdviceFuzzTest
{
	static final int DEFAULT_COUNT = 300;
	static final long DEFAULT_SEED = 20261208L;

	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);
	private final List<SlayerTaskDef> tasks = AdviceFixtures.holdableTasks(data);
	private final List<Integer> equipmentIds = new ArrayList<>();
	/** Non-equipment items the advice cares about: runes, task items, travel and location item requirements. */
	private final List<Integer> otherIds;
	private final List<Quest> quests = new ArrayList<>(data.referencedQuests());

	public AdviceFuzzTest()
	{
		for (EquipmentItem i : data.items())
		{
			equipmentIds.add(i.getId());
		}
		Set<Integer> other = new TreeSet<>();
		for (Spell s : data.spells())
		{
			s.getRunes().forEach(r -> other.add(r.getItemId()));
		}
		for (TaskInfo info : data.taskInfos())
		{
			for (TaskItem item : info.getItems())
			{
				other.addAll(item.getCarriedItemIds());
			}
		}
		for (TravelMethod m : data.travelMethods())
		{
			m.getRequirements().forEach(r -> collectItems(r, other));
		}
		for (Location l : data.locations())
		{
			l.getRequirements().forEach(r -> collectItems(r, other));
		}
		otherIds = new ArrayList<>(other);
	}

	private static void collectItems(Requirement r, Set<Integer> out)
	{
		if (r instanceof ItemRequirement)
		{
			out.addAll(((ItemRequirement) r).getItemIds());
		}
		else if (r instanceof AnyOfRequirement)
		{
			((AnyOfRequirement) r).getOf().forEach(o -> collectItems(o, out));
		}
	}

	@Test
	public void randomPlayersAndTasksKeepTheInvariants()
	{
		int count = Integer.getInteger("fuzz.count", DEFAULT_COUNT);
		long seed = Long.getLong("fuzz.seed", DEFAULT_SEED);
		Random random = new Random(seed);
		List<String> failures = new ArrayList<>();
		long start = System.nanoTime();
		for (int n = 0; n < count; n++)
		{
			Archetype player = player(random);
			AdviceOptions options = options(random, player);
			SlayerTask task = task(random);
			String where = "case " + n + " (seed " + seed + ") " + task.getName() + " " + task.getKey()
				+ task.getMaster().map(m -> " from " + m).orElse("") + " " + options;
			TaskAdvice advice;
			try
			{
				advice = service.build(task, player.getProfile(), player.getItems(), options);
			}
			catch (RuntimeException e)
			{
				failures.add(where + ": threw " + e);
				continue;
			}
			int before = failures.size();
			AdviceSweepTest.check(data, where, task, player, options, advice, failures);
			usesOnlyAllowedStorages(where, player, options, advice, failures);
			if (failures.size() > before && Boolean.getBoolean("fuzz.verbose"))
			{
				System.out.println(where + "\n" + player.getProfile().getLevels() + "\n" + AdviceText.render(advice));
			}
		}
		System.out.printf(Locale.ROOT, "advice fuzz: %d cases, seed %d, %d ms%n", count, seed,
			(System.nanoTime() - start) / 1_000_000);
		assertTrue(failures.size() + " failures, first: " + failures.subList(0, Math.min(10, failures.size())),
			failures.isEmpty());
	}

	/** With "Use banked items" off, the loadout must come from what is carried. */
	private void usesOnlyAllowedStorages(String where, Archetype a, AdviceOptions options, TaskAdvice advice,
		List<String> failures)
	{
		Set<ItemStorage> storages = options.getGear().getStorages();
		advice.getGear().flatMap(GearAdvice::best).ifPresent(b -> b.getLoadout().getItems().values().forEach(item ->
		{
			boolean owned = a.getItems().quantity(item.getId(), storages) > 0
				|| a.getItems().itemIds().stream().anyMatch(id -> a.getItems().quantity(id, storages) > 0
				&& data.equipment(id).map(e -> e.getCanonicalId() == item.getId()).orElse(false));
			if (!owned)
			{
				failures.add(where + ": " + item.getName() + " not in " + storages);
			}
		}));
	}

	private Archetype player(Random r)
	{
		PlayerProfile.PlayerProfileBuilder p = PlayerProfile.builder();
		// Mostly coherent accounts (one base level with spread), sometimes anything from 1 to 99.
		boolean wild = r.nextInt(4) == 0;
		int base = 1 + r.nextInt(99);
		for (Skill skill : Skill.values())
		{
			int level = wild ? 1 + r.nextInt(99) : clamp(base + r.nextInt(21) - 10, 1, 99);
			p.level(skill, skill == Skill.HITPOINTS ? Math.max(10, level) : level);
		}
		PlayerProfile partial = p.build();
		p.combatLevel(Experience.getCombatLevel(partial.level(Skill.ATTACK), partial.level(Skill.STRENGTH),
			partial.level(Skill.DEFENCE), partial.level(Skill.HITPOINTS), partial.level(Skill.MAGIC),
			partial.level(Skill.RANGED), partial.level(Skill.PRAYER)));
		double questShare = r.nextDouble();
		for (Quest q : quests)
		{
			double x = r.nextDouble();
			if (x < questShare)
			{
				p.quest(q, x < questShare * 0.8 ? QuestState.FINISHED : QuestState.IN_PROGRESS);
			}
		}
		for (DiaryRegion region : DiaryRegion.values())
		{
			for (DiaryTier tier : DiaryTier.values())
			{
				if (r.nextInt(3) == 0)
				{
					p.diary(new Diary(region, tier));
				}
			}
		}
		for (SlayerUnlockRequirement u : data.slayerUnlocks())
		{
			if (r.nextInt(3) == 0)
			{
				p.slayerUnlockRow(u.getUnlockRow());
			}
		}
		Spellbook[] books = Spellbook.values();
		int book = r.nextInt(books.length + 1);
		p.spellbook(book == books.length ? Optional.empty() : Optional.of(books[book]));
		AccountType[] types = AccountType.values();
		p.accountType(types[r.nextInt(types.length)]);
		p.members(r.nextInt(5) != 0);

		OwnedItems.Builder items = OwnedItems.builder();
		boolean bankKnown = r.nextBoolean();
		ItemStorage[] storages = bankKnown ? ItemStorage.values()
			: new ItemStorage[]{ItemStorage.INVENTORY, ItemStorage.WORN, ItemStorage.RUNE_POUCH};
		for (ItemStorage s : storages)
		{
			items.seen(s);
		}
		if (bankKnown)
		{
			items.bankCapturedAt(Instant.parse("2026-12-01T00:00:00Z"));
		}
		int equipment = r.nextInt(4) == 0 ? 0 : r.nextInt(120);
		for (int i = 0; i < equipment; i++)
		{
			int id = equipmentIds.get(r.nextInt(equipmentIds.size()));
			items.add(storages[r.nextInt(storages.length)], id, quantity(r));
		}
		int other = r.nextInt(40);
		for (int i = 0; i < other; i++)
		{
			int id = otherIds.get(r.nextInt(otherIds.size()));
			items.add(storages[r.nextInt(storages.length)], id, quantity(r));
		}
		return new Archetype("fuzz", "random player", p.build(), items.build());
	}

	private static int quantity(Random r)
	{
		switch (r.nextInt(4))
		{
			case 0:
				return 1;
			case 1:
				return 1 + r.nextInt(99);
			case 2:
				return 100 + r.nextInt(900);
			default:
				return 1000 + r.nextInt(100_000);
		}
	}

	private static AdviceOptions options(Random r, Archetype player)
	{
		Set<Potion> potions = EnumSet.noneOf(Potion.class);
		Set<Prayer> prayers = EnumSet.noneOf(Prayer.class);
		for (Potion potion : Potion.values())
		{
			if (r.nextInt(6) == 0)
			{
				potions.add(potion);
			}
		}
		for (Prayer prayer : Prayer.values())
		{
			if (r.nextInt(8) == 0)
			{
				prayers.add(prayer);
			}
		}
		GearOptions.GearOptionsBuilder gear = GearOptions.builder()
			.minAmmo(1 + r.nextInt(500)).minCasts(1 + r.nextInt(500))
			.includeUnconfirmedRequirements(r.nextBoolean());
		if (r.nextInt(4) == 0)
		{
			gear.storages(ImmutableSet.of(ItemStorage.INVENTORY, ItemStorage.WORN, ItemStorage.RUNE_POUCH));
		}
		if (r.nextInt(5) == 0 && !player.getItems().itemIds().isEmpty())
		{
			List<Integer> owned = new ArrayList<>(player.getItems().itemIds());
			gear.excludedItemIds(ImmutableSet.of(owned.get(r.nextInt(owned.size()))));
		}
		return AdviceOptions.builder()
			.ironman(r.nextBoolean())
			.cannon(r.nextBoolean())
			.bursting(r.nextBoolean())
			.allowWilderness(r.nextBoolean())
			.assumptions(r.nextBoolean() ? ImmutableSet.of(Assumption.HOUSE_FAIRY_RING) : ImmutableSet.of())
			.combat(CombatAssumptions.of(potions, prayers))
			.gear(gear.build())
			.build();
	}

	private SlayerTask task(Random r)
	{
		SlayerTaskDef def = tasks.get(r.nextInt(tasks.size()));
		SlayerTask.SlayerTaskBuilder b = SlayerTask.builder().key(def.getKey()).name(def.getName())
			.definition(Optional.of(def)).remaining(1 + r.nextInt(300))
			.initialAmount(r.nextInt(5) == 0 ? OptionalInt.empty() : OptionalInt.of(300));
		if (!def.getMasters().isEmpty() && r.nextInt(6) != 0)
		{
			MasterAssignment m = def.getMasters().get(r.nextInt(def.getMasters().size()));
			b.master(Optional.of(m.getMaster()));
			if (!m.getKonarAreaIds().isEmpty())
			{
				b.konarAreaId(OptionalInt.of(m.getKonarAreaIds().get(r.nextInt(m.getKonarAreaIds().size()))));
			}
		}
		return b.build();
	}

	private static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(hi, v));
	}
}
