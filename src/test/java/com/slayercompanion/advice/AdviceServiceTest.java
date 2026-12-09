package com.slayercompanion.advice;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.advice.InventoryItem.Category;
import com.slayercompanion.advice.InventoryItem.Ownership;
import com.slayercompanion.advice.TaskItemStatus.Status;
import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.Potion;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.Supply;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.gear.StyleLoadout;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.task.SlayerTask;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Unit tests for {@link AdviceService} and {@link InventoryAdvisor}, one rule per test, on real data. */
public class AdviceServiceTest
{
	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);

	// ---- task states

	@Test
	public void unknownTaskHasOnlyHeaderAndWarning()
	{
		SlayerTask task = SlayerTask.builder().key(TaskKey.of(999)).name("Mystery beasts").remaining(5).build();
		Archetype a = Archetypes.midMain();
		TaskAdvice advice = service.build(task, a.getProfile(), a.getItems(), AdviceOptions.DEFAULTS);
		assertFalse(advice.isKnownTask());
		assertEquals("Mystery beasts", advice.getHeader().getTaskName());
		assertEquals(5, advice.getHeader().getRemaining());
		assertFalse(advice.getMonster().isPresent());
		assertFalse(advice.getGear().isPresent());
		assertTrue(advice.getInventory().isEmpty());
	}

	@Test
	public void genericBossTaskHasNoMonster()
	{
		SlayerTaskDef generic = data.task(TaskKey.of(TaskKey.BOSS_TASK_ID)).get();
		Archetype a = Archetypes.maxedMain();
		TaskAdvice advice = service.build(AdviceFixtures.assigned(generic), a.getProfile(), a.getItems(),
			AdviceOptions.DEFAULTS);
		assertTrue(advice.hasWarning(AdviceWarning.Kind.NO_MONSTER));
		assertFalse(advice.getThreat().isPresent());
	}

	@Test
	public void bankNeverScannedIsWarned()
	{
		Archetype a = Archetypes.midMain();
		OwnedItems noBank = copy(a.getItems(), s -> s != ItemStorage.BANK, id -> true).build();
		assertTrue(build("Banshees", a.getProfile(), noBank, AdviceOptions.DEFAULTS)
			.hasWarning(AdviceWarning.Kind.BANK_NEVER_SCANNED));
		assertFalse(build("Banshees", a.getProfile(), a.getItems(), AdviceOptions.DEFAULTS)
			.hasWarning(AdviceWarning.Kind.BANK_NEVER_SCANNED));
	}

	// ---- protection

	@Test
	public void missingProtectionIsListedAsMissing()
	{
		Archetype a = Archetypes.midMain();
		TaskItem earmuffs = need("Banshees", "earmuffs");
		OwnedItems none = copy(a.getItems(), s -> true, id -> !earmuffs.getWornItemIds().contains(id)).build();
		TaskAdvice advice = build("Banshees", a.getProfile(), none, AdviceOptions.DEFAULTS);
		assertEquals(Status.MISSING, status(advice, "earmuffs"));
		assertTrue(advice.hasWarning(AdviceWarning.Kind.MANDATORY_ITEM_MISSING));
		InventoryItem line = line(advice, earmuffs.getLabel());
		assertEquals(Ownership.MISSING, line.getOwnership());
		assertTrue(line.isMandatory());
	}

	@Test
	public void ownedProtectionIsWornInEveryStyle()
	{
		Archetype a = Archetypes.midMain();
		TaskItem earmuffs = need("Banshees", "earmuffs");
		OwnedItems withMuffs = copy(a.getItems(), s -> true, id -> !earmuffs.getWornItemIds().contains(id))
			.add(ItemStorage.BANK, equipmentId("Earmuffs"), 1).build();
		TaskAdvice advice = build("Banshees", a.getProfile(), withMuffs, AdviceOptions.DEFAULTS);
		assertEquals(Status.WORN, status(advice, "earmuffs"));
		for (StyleLoadout s : advice.getGear().get().getResult().getByStyle().values())
		{
			assertEquals(equipmentId("Earmuffs"), s.getLoadout().item(EquipmentSlot.HEAD).get().getId());
		}
		assertFalse(advice.hasWarning(AdviceWarning.Kind.MANDATORY_ITEM_MISSING));
	}

	@Test
	public void superAntifireReplacesTheShield()
	{
		Archetype a = Archetypes.maxedMain();
		TaskItem fire = need("Blue Dragons", "dragonfire");
		int shield = equipmentId("Anti-dragon shield");

		OwnedItems shieldOnly = copy(a.getItems(), s -> true, id -> true).add(ItemStorage.BANK, shield, 1).build();
		TaskAdvice worn = build("Blue Dragons", a.getProfile(), shieldOnly, AdviceOptions.DEFAULTS);
		assertEquals(Status.WORN, status(worn, "dragonfire"));
		assertEquals(shield, worn.getGear().get().best().get().getLoadout().item(EquipmentSlot.SHIELD).get()
			.getId());

		int potion = fire.getCarriedItemIds().get(0);
		OwnedItems both = copy(shieldOnly, s -> true, id -> true).add(ItemStorage.BANK, potion, 5).build();
		TaskAdvice carried = build("Blue Dragons", a.getProfile(), both, AdviceOptions.DEFAULTS);
		assertEquals(Status.CARRIED, status(carried, "dragonfire"));
		InventoryItem line = line(carried, fire.getLabel());
		assertEquals(Ownership.OWNED, line.getOwnership());
		assertEquals(Optional.of(potion), line.getOwnedItemId());

		TaskAdvice neither = build("Blue Dragons", a.getProfile(), a.getItems(), AdviceOptions.DEFAULTS);
		assertEquals(Status.MISSING, status(neither, "dragonfire"));
	}

	@Test
	public void babyDragonsNeedNoDragonfireProtection()
	{
		TaskItem fire = need("Blue Dragons", "dragonfire");
		assertFalse(fire.appliesTo("baby-blue-dragon#1"));
		assertTrue(fire.appliesTo("blue-dragon#1"));
	}

	@Test
	public void eliteKourendDiaryExemptsBootsOfStone()
	{
		Archetype maxed = Archetypes.maxedMain();
		TaskAdvice advice = build("Hydras", maxed.getProfile(), maxed.getItems(), AdviceOptions.DEFAULTS);
		assertEquals(Status.EXEMPT, status(advice, "karuulm-boots"));
		assertTrue(advice.getInventory().stream().noneMatch(i -> i.getLabel().startsWith("Boots of stone")));

		Archetype mid = Archetypes.midMain();
		assertEquals(Status.MISSING, status(build("Hydras", mid.getProfile(), mid.getItems(), AdviceOptions.DEFAULTS),
			"karuulm-boots"));
	}

	// ---- finishing, access, weapons

	@Test
	public void finishingItemMentionsTheAutoUnlock()
	{
		Archetype maxed = Archetypes.maxedMain();
		TaskItem hammer = need("Gargoyles", "rock-hammer");
		OwnedItems withHammer = copy(maxed.getItems(), s -> true, id -> true)
			.add(ItemStorage.BANK, hammer.getCarriedItemIds().get(0), 1).build();
		TaskAdvice advice = build("Gargoyles", maxed.getProfile(), withHammer, AdviceOptions.DEFAULTS);
		InventoryItem line = line(advice, hammer.getLabel());
		assertEquals(Ownership.OWNED, line.getOwnership());
		assertTrue(line.getReason(), line.getReason().contains("used automatically: Gargoyle Smasher"));

		PlayerProfile noUnlocks = maxed.getProfile().toBuilder().clearSlayerUnlockRows().build();
		InventoryItem plain = line(build("Gargoyles", noUnlocks, withHammer, AdviceOptions.DEFAULTS), hammer.getLabel());
		assertEquals(hammer.getReason(), plain.getReason());
	}

	@Test
	public void noWeaponThatCanDamageIsExplained()
	{
		Archetype fresh = Archetypes.freshIronman();
		TaskAdvice advice = build("Kurask", fresh.getProfile(), fresh.getItems(), AdviceOptions.DEFAULTS);
		assertTrue(advice.hasWarning(AdviceWarning.Kind.NO_LOADOUT));
		assertEquals(Status.MISSING, status(advice, "leaf-bladed"));
		Archetype maxed = Archetypes.maxedMain();
		assertEquals(Status.SATISFIED, status(build("Kurask", maxed.getProfile(), maxed.getItems(),
			AdviceOptions.DEFAULTS), "leaf-bladed"));
	}

	// ---- poison

	@Test
	public void poisonousMonsterAddsAnAntipoison()
	{
		Archetype mid = Archetypes.midMain();
		Supply antipoison = data.supply(Supply.ANTIPOISON);
		TaskAdvice none = build("Kalphites", mid.getProfile(), mid.getItems(), AdviceOptions.DEFAULTS);
		assertEquals(Ownership.MISSING, category(none, Category.POISON_CURE).getOwnership());
		OwnedItems with = copy(mid.getItems(), s -> true, id -> true)
			.add(ItemStorage.BANK, antipoison.getItemIds().get(0), 3).build();
		assertEquals(Ownership.OWNED, category(build("Kalphites", mid.getProfile(), with, AdviceOptions.DEFAULTS),
			Category.POISON_CURE).getOwnership());
		assertFalse(build("Abyssal Demons", mid.getProfile(), mid.getItems(), AdviceOptions.DEFAULTS).getInventory()
			.stream().anyMatch(i -> i.getCategory() == Category.POISON_CURE));
	}

	@Test
	public void venomWithOnlyAntipoisonSaysItTakesTwoDoses()
	{
		Archetype maxed = Archetypes.maxedMain();
		Supply antipoison = data.supply(Supply.ANTIPOISON);
		Set<Integer> antivenom = ImmutableSet.copyOf(data.supply(Supply.ANTIVENOM).getItemIds());
		int plain = antipoison.getItemIds().stream().filter(id -> !antivenom.contains(id)).findFirst().get();
		OwnedItems owned = copy(maxed.getItems(), s -> true, id -> !antivenom.contains(id))
			.add(ItemStorage.BANK, plain, 2).build();
		TaskAdvice advice = build(TaskKey.boss(98, 23), maxed.getProfile(), owned, AdviceOptions.DEFAULTS);
		InventoryItem cure = category(advice, Category.POISON_CURE);
		assertEquals(antipoison.getLabel(), cure.getLabel());
		assertTrue(cure.getReason().contains("second dose"));
	}

	// ---- route items

	@Test
	public void routeItemIsListedWhenTheRouteIsUsable()
	{
		Archetype mid = Archetypes.midMain();
		TaskAdvice advice = build("Goblins", mid.getProfile(), mid.getItems(), AdviceOptions.DEFAULTS);
		LocationChoice choice = advice.getLocation().get();
		assertTrue(choice.getRoute().isPresent());
		InventoryItem teleport = category(advice, Category.TELEPORT);
		assertEquals(Ownership.OWNED, teleport.getOwnership());
	}

	@Test
	public void assumedPotionsOfTheRecommendedStyleAreInTheBringList()
	{
		Archetype mid = Archetypes.midMain();
		AdviceOptions boosted = AdviceOptions.builder().combat(CombatAssumptions.of(
			ImmutableSet.of(Potion.SUPER_COMBAT, Potion.RANGING, Potion.IMBUED_HEART), ImmutableSet.of())).build();
		TaskAdvice advice = build("Hill Giants", mid.getProfile(), mid.getItems(), boosted);
		CombatStyle style = advice.getGear().get().getResult().getBest().get().getDps().getCombatStyle();
		Set<String> extras = advice.getInventory().stream().filter(i -> i.getCategory() == Category.EXTRA)
			.map(InventoryItem::getLabel).collect(Collectors.toSet());
		assertEquals(advice.getInventory().toString(), style == CombatStyle.MELEE, extras.contains("Super combat potion"));
		assertEquals(style == CombatStyle.RANGED, extras.contains("Ranging potion"));
		assertEquals(style == CombatStyle.MAGIC, extras.contains("Imbued heart"));

		TaskAdvice plain = build("Hill Giants", mid.getProfile(), mid.getItems(), AdviceOptions.DEFAULTS);
		assertTrue(plain.getInventory().stream().noneMatch(i -> i.getReason().contains("DPS shown assumes")));
	}

	@Test
	public void walkableLocationIsShownWithoutARoute()
	{
		Archetype mid = Archetypes.midMain();
		TaskAdvice advice = build("Gargoyles", mid.getProfile(), mid.getItems(), AdviceOptions.DEFAULTS);
		LocationChoice choice = advice.getLocation().get();
		assertEquals(LocationOption.Reach.UNREACHABLE, choice.getChosen().get().getReach());
		assertFalse(choice.getRoute().isPresent());
		assertFalse(choice.getCaveats().isEmpty());
		assertTrue(advice.hasWarning(AdviceWarning.Kind.NO_ROUTE));
		assertTrue(advice.getInventory().stream().noneMatch(i -> i.getCategory() == Category.TELEPORT));
	}

	@Test
	public void noRouteWarningNamesOnlyTransportAndEntryIsSaidApart()
	{
		// Lunar Isle: entry needs (partial) Lunar Diplomacy; the plugin cannot read partial progress, so entry is
		// unknown, and a fresh account cannot cast Moonclan Teleport. The warning used to list the entry
		// condition as if it were a missing teleport.
		Archetype fresh = Archetypes.freshIronman();
		TaskAdvice advice = build("Suqahs", fresh.getProfile(), fresh.getItems(), AdviceOptions.DEFAULTS);
		String noRoute = warning(advice, AdviceWarning.Kind.NO_ROUTE);
		assertTrue(noRoute, noRoute.contains("Moonclan Teleport"));
		assertFalse(noRoute, noRoute.contains("Partial completion"));
		String entry = warning(advice, AdviceWarning.Kind.LOCATION_UNCERTAIN);
		assertTrue(entry, entry.startsWith("Could not check entry: ") && entry.contains("Partial completion"));
	}

	private static String warning(TaskAdvice advice, AdviceWarning.Kind kind)
	{
		return advice.getWarnings().stream().filter(w -> w.getKind() == kind).map(AdviceWarning::getText).findFirst()
			.orElseThrow(() -> new AssertionError("no " + kind + " in " + advice.getWarnings()));
	}

	@Test
	public void uncertainLocationCarriesItsCaveat()
	{
		Archetype maxed = Archetypes.maxedMain();
		TaskAdvice advice = build("Warped Creatures", maxed.getProfile(), maxed.getItems(), AdviceOptions.DEFAULTS);
		LocationChoice choice = advice.getLocation().get();
		assertEquals(LocationOption.Reach.UNCERTAIN, choice.getChosen().get().getReach());
		assertTrue(choice.getCaveats().toString(), choice.getCaveats().stream()
			.anyMatch(c -> c.contains("Path of Glouphrie")));
		assertTrue(advice.hasWarning(AdviceWarning.Kind.LOCATION_UNCERTAIN));
	}

	@Test
	public void konarTaskStaysInHerAreaAndOnTask()
	{
		Archetype maxed = Archetypes.maxedMain();
		SlayerTaskDef def = task("Abyssal Demons");
		int area = def.getMasters().stream().filter(m -> m.getMaster() == SlayerMaster.KONAR).findFirst().get()
			.getKonarAreaIds().get(0);
		SlayerTask task = SlayerTask.builder().key(def.getKey()).name(def.getName()).definition(Optional.of(def))
			.remaining(50).master(Optional.of(SlayerMaster.KONAR)).konarAreaId(OptionalInt.of(area)).build();
		TaskAdvice advice = service.build(task, maxed.getProfile(), maxed.getItems(), AdviceOptions.DEFAULTS);
		assertEquals(area, advice.getLocation().get().getChosen().get().getLocation().getKonarAreaId().getAsInt());
		assertTrue(advice.getGear().get().isOnTask());
		assertEquals(data.konarArea(area).get().getName(), advice.getHeader().getKonarArea().get());
	}

	/**
	 * Konar may assign an area for which no location is curated. The advice must still build: header with the area,
	 * gear, and a NO_LOCATION warning instead of a location from another area.
	 */
	@Test
	public void konarAreaWithoutACuratedLocationSaysSo()
	{
		// Every Konar area of every task is curated (LocationCoverageTest), so a data gap is simulated
		// with a real area this task has no location in: Giants' Den (48) for abyssal demons.
		Archetype maxed = Archetypes.maxedMain();
		SlayerTaskDef def = task("Abyssal Demons");
		int area = 48;
		assertTrue(data.locations(def.getKey()).stream()
			.noneMatch(l -> l.getKonarAreaId().isPresent() && l.getKonarAreaId().getAsInt() == area));
		SlayerTask task = SlayerTask.builder().key(def.getKey()).name(def.getName())
			.definition(Optional.of(def)).remaining(50).master(Optional.of(SlayerMaster.KONAR))
			.konarAreaId(OptionalInt.of(area)).build();
		TaskAdvice advice = service.build(task, maxed.getProfile(), maxed.getItems(), AdviceOptions.DEFAULTS);
		assertEquals(data.konarArea(area).get().getName(), advice.getHeader().getKonarArea().get());
		assertTrue(advice.getGear().isPresent());
		assertFalse("must not suggest another area", advice.getLocation().flatMap(LocationChoice::getChosen).isPresent());
		assertTrue(advice.hasWarning(AdviceWarning.Kind.NO_LOCATION));
	}

	// ---- cannon, burst, ironman

	/**
	 * Positive control for the ironman rule: with a cannon owned and the quest done, some task gets cannon supplies
	 * and some gets burst runes; in ironman mode, across every task, none does and no loadout casts a multi-target
	 * spell.
	 */
	@Test
	public void ironmanNeverGetsCannonOrBurst()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems.Builder b = copy(maxed.getItems(), s -> true, id -> true);
		for (String part : new String[]{Supply.CANNON_BASE, Supply.CANNON_STAND, Supply.CANNON_BARRELS,
			Supply.CANNON_FURNACE})
		{
			b.add(ItemStorage.BANK, data.supply(part).getItemIds().get(0), 1);
		}
		b.add(ItemStorage.BANK, data.supply(Supply.CANNONBALLS).getItemIds().get(0), 2000);
		OwnedItems withCannon = b.build();
		PlayerProfile profile = maxed.getProfile();
		assertEquals(QuestState.FINISHED, profile.questState(Quest.DWARF_CANNON));
		AdviceOptions wants = AdviceOptions.builder().cannon(true).bursting(true).build();
		AdviceOptions ironman = wants.toBuilder().ironman(true).build();

		int cannon = 0;
		int burst = 0;
		for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
		{
			SlayerTask task = AdviceFixtures.assigned(def);
			TaskAdvice normal = service.build(task, profile, withCannon, wants);
			cannon += normal.getLocation().map(l -> l.isCannonSuggested() ? 1 : 0).orElse(0);
			burst += normal.getLocation().map(l -> l.isBurstSuggested() ? 1 : 0).orElse(0);

			TaskAdvice iron = service.build(task, profile, withCannon, ironman);
			assertTrue(iron.isIronman());
			assertTrue(def.getName(), iron.getInventory().stream()
				.noneMatch(i -> i.getCategory() == Category.CANNON || i.getCategory() == Category.BURST));
			iron.getLocation().ifPresent(l -> assertFalse(def.getName(), l.isCannonSuggested() || l.isBurstSuggested()));
			iron.getGear().ifPresent(g -> g.getResult().getByStyle().values().forEach(s ->
				assertFalse(def.getName(), s.getLoadout().getSpell().map(sp -> sp.isMultiTarget()).orElse(false))));
		}
		assertTrue("cannon suggested somewhere: " + cannon, cannon > 10);
		assertTrue("burst suggested somewhere: " + burst, burst > 0);
	}

	@Test
	public void cannonNeedsEveryPartAndTheQuest()
	{
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems.Builder b = copy(maxed.getItems(), s -> true, id -> true);
		for (String part : new String[]{Supply.CANNON_BASE, Supply.CANNON_STAND, Supply.CANNON_BARRELS})
		{
			b.add(ItemStorage.BANK, data.supply(part).getItemIds().get(0), 1);
		}
		b.add(ItemStorage.BANK, data.supply(Supply.CANNONBALLS).getItemIds().get(0), 2000);
		OwnedItems noFurnace = b.build();
		AdviceOptions wants = AdviceOptions.builder().cannon(true).build();
		for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
		{
			TaskAdvice advice = service.build(AdviceFixtures.assigned(def), maxed.getProfile(), noFurnace, wants);
			assertFalse(def.getName(), advice.getLocation().map(LocationChoice::isCannonSuggested).orElse(false));
		}
	}

	// ---- helpers

	private TaskAdvice build(String taskName, PlayerProfile profile, OwnedItems owned, AdviceOptions options)
	{
		return service.build(AdviceFixtures.assigned(task(taskName)), profile, owned, options);
	}

	private TaskAdvice build(TaskKey key, PlayerProfile profile, OwnedItems owned, AdviceOptions options)
	{
		return service.build(AdviceFixtures.assigned(data.task(key).get()), profile, owned, options);
	}

	private SlayerTaskDef task(String name)
	{
		return data.tasks().stream().filter(t -> t.getName().equals(name) && !t.isBoss()).findFirst().get();
	}

	private TaskItem need(String taskName, String id)
	{
		return data.taskInfo(task(taskName).getKey()).get().getItems().stream().filter(i -> i.getId().equals(id))
			.findFirst().get();
	}

	private int equipmentId(String name)
	{
		Collection<EquipmentItem> items = data.items();
		return items.stream().filter(i -> i.getName().equals(name)).findFirst().get().getCanonicalId();
	}

	private static Status status(TaskAdvice advice, String id)
	{
		return advice.getTaskItems().stream().filter(s -> s.getItem().getId().equals(id)).findFirst().get().getStatus();
	}

	private static InventoryItem line(TaskAdvice advice, String label)
	{
		List<InventoryItem> lines = advice.getInventory().stream().filter(i -> i.getLabel().equals(label))
			.collect(Collectors.toList());
		assertEquals(label + " in " + advice.getInventory(), 1, lines.size());
		return lines.get(0);
	}

	private static InventoryItem category(TaskAdvice advice, Category category)
	{
		return advice.getInventory().stream().filter(i -> i.getCategory() == category).findFirst()
			.orElseThrow(() -> new AssertionError("no " + category + " in " + advice.getInventory()));
	}

	/** A copy of the items, keeping only the storages and ids the filters accept. */
	private static OwnedItems.Builder copy(OwnedItems owned, Predicate<ItemStorage> storages, Predicate<Integer> ids)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		owned.getBankCapturedAt().ifPresent(b::bankCapturedAt);
		for (ItemStorage s : ItemStorage.values())
		{
			if (!storages.test(s) || (s == ItemStorage.BANK && !owned.isBankKnown()))
			{
				continue;
			}
			b.seen(s);
			for (Map.Entry<Integer, Integer> e : owned.contents(s).entrySet())
			{
				if (ids.test(e.getKey()))
				{
					b.add(s, e.getKey(), e.getValue());
				}
			}
		}
		return b;
	}
}
