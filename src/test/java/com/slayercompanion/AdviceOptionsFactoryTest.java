package com.slayercompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.AdviceWarning;
import com.slayercompanion.advice.IronmanMode;
import com.slayercompanion.advice.LocationChoice;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.combat.Potion;
import com.slayercompanion.combat.Prayer;
import com.slayercompanion.config.MagicBoost;
import com.slayercompanion.config.MagicPrayers;
import com.slayercompanion.config.MeleeBoost;
import com.slayercompanion.config.MeleePrayers;
import com.slayercompanion.config.RangedBoost;
import com.slayercompanion.config.RangedPrayers;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.gear.ExcludedItem;
import com.slayercompanion.gear.StyleLoadout;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.task.SlayerTask;
import java.util.EnumSet;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.Test;

/** Each config option reaches the advice the way its description says. */
public class AdviceOptionsFactoryTest
{
	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);
	private final SlayerCompanionConfig config = mock(SlayerCompanionConfig.class, CALLS_REAL_METHODS);
	private final Archetype maxed = Archetypes.maxedMain();
	private final Archetype mid = Archetypes.midMain();

	private AdviceOptions options(Archetype a)
	{
		return AdviceOptionsFactory.from(config, a.getProfile(), data);
	}

	private TaskAdvice advice(String task, Archetype a)
	{
		return advice(task(task), a);
	}

	private TaskAdvice advice(SlayerTask task, Archetype a)
	{
		return service.build(task, a.getProfile(), a.getItems(), options(a));
	}

	private SlayerTask task(String name)
	{
		return AdviceFixtures.assigned(data.tasks().stream().filter(t -> t.getName().equals(name)).findFirst()
			.orElseThrow(() -> new AssertionError(name)));
	}

	private static double dps(TaskAdvice advice, CombatStyle style)
	{
		return advice.getGear().get().getResult().forStyle(style).get().getDps().getDps();
	}

	@Test
	public void defaults()
	{
		AdviceOptions o = options(mid);
		assertFalse(o.isIronman());
		assertTrue(o.isCannon());
		assertFalse(o.isBursting());
		assertFalse(o.isAllowWilderness());
		assertTrue(o.getAssumptions().isEmpty());
		assertTrue(o.getCombat().getPotions().isEmpty());
		assertTrue(o.getCombat().getPrayers().isEmpty());
		assertTrue(o.getGear().getExcludedItemIds().isEmpty());
		assertEquals(EnumSet.allOf(ItemStorage.class), EnumSet.copyOf(o.getGear().getStorages()));
		assertEquals(100, o.getGear().getMinAmmo());
		assertEquals(100, o.getGear().getMinCasts());
		assertFalse(o.getGear().isIncludeUnconfirmedRequirements());
	}

	@Test
	public void ironmanAutoFollowsTheAccountAndOverridesCannonAndBursting()
	{
		when(config.bursting()).thenReturn(true);
		assertTrue(options(Archetypes.midIronman()).isIronman());
		assertFalse(options(mid).isIronman());
		assertFalse(options(Archetypes.midIronman()).isCannonAllowed());
		assertFalse(options(Archetypes.midIronman()).isBurstingAllowed());
		assertTrue(options(mid).isCannonAllowed());
		assertTrue(options(mid).isBurstingAllowed());

		when(config.ironmanMode()).thenReturn(IronmanMode.ON);
		assertTrue(options(mid).isIronman());
		assertFalse(options(mid).isBurstingAllowed());
		when(config.ironmanMode()).thenReturn(IronmanMode.OFF);
		assertFalse(options(Archetypes.midIronman()).isIronman());
		assertTrue(options(Archetypes.midIronman()).isBurstingAllowed());
		assertFalse("advice carries the resolved mode", advice("Hill Giants", Archetypes.midIronman()).isIronman());
	}

	@Test
	public void cannonBurstingTravelTogglesMapStraight()
	{
		when(config.cannon()).thenReturn(false);
		when(config.bursting()).thenReturn(true);
		when(config.wilderness()).thenReturn(true);
		when(config.houseFairyRing()).thenReturn(true);
		AdviceOptions o = options(mid);
		assertFalse(o.isCannon());
		assertTrue(o.isBursting());
		assertTrue(o.isAllowWilderness());
		assertEquals(ImmutableSet.of(Assumption.HOUSE_FAIRY_RING), o.getAssumptions());
	}

	@Test
	public void potionsAndPrayersRaiseThatStylesDps()
	{
		TaskAdvice plain = advice("Hill Giants", maxed);
		when(config.meleeBoost()).thenReturn(MeleeBoost.SUPER);
		when(config.meleePrayers()).thenReturn(MeleePrayers.PIETY);
		when(config.rangedBoost()).thenReturn(RangedBoost.RANGING);
		when(config.rangedPrayers()).thenReturn(RangedPrayers.RIGOUR);
		when(config.magicBoost()).thenReturn(MagicBoost.SATURATED_HEART);
		when(config.magicPrayers()).thenReturn(MagicPrayers.AUGURY);
		AdviceOptions o = options(maxed);
		assertEquals(ImmutableSet.of(Potion.SUPER_COMBAT, Potion.RANGING, Potion.SATURATED_HEART),
			o.getCombat().getPotions());
		assertEquals(ImmutableSet.of(Prayer.PIETY, Prayer.RIGOUR, Prayer.AUGURY), o.getCombat().getPrayers());
		TaskAdvice boosted = advice("Hill Giants", maxed);
		assertEquals(o.getCombat().getPotions(), boosted.getGear().get().getAssumptions().getPotions());
		for (CombatStyle style : CombatStyle.values())
		{
			assertTrue(style + " DPS rises", dps(boosted, style) > dps(plain, style));
		}
	}

	@Test
	public void meleeTierPairsBothPrayers()
	{
		when(config.meleePrayers()).thenReturn(MeleePrayers.TIER_3);
		assertEquals(ImmutableSet.of(Prayer.INCREDIBLE_REFLEXES, Prayer.ULTIMATE_STRENGTH),
			options(mid).getCombat().getPrayers());
	}

	@Test
	public void excludedItemNamesAreMatchedIgnoringCaseAndSpaces()
	{
		EquipmentItem whip = data.items().stream().filter(i -> i.getName().equals("Abyssal whip")).findFirst().get();
		ImmutableSet<Integer> ids = AdviceOptionsFactory.excludedItemIds(" abyssal WHIP ,, no such item ,", data);
		assertTrue(ids.contains(whip.getId()));
		assertTrue(ids.contains(whip.getCanonicalId()));
		assertTrue(AdviceOptionsFactory.excludedItemIds("", data).isEmpty());
		assertTrue(AdviceOptionsFactory.excludedItemIds("no such item", data).isEmpty());
	}

	@Test
	public void excludedWeaponIsNotSuggested()
	{
		TaskAdvice plain = advice("Hill Giants", maxed);
		StyleLoadout melee = plain.getGear().get().getResult().forStyle(CombatStyle.MELEE).get();
		String weapon = melee.getLoadout().weapon().get().getName();
		when(config.excludedItems()).thenReturn(weapon.toUpperCase());
		TaskAdvice without = advice("Hill Giants", maxed);
		String replacement = without.getGear().get().getResult().forStyle(CombatStyle.MELEE).get().getLoadout()
			.weapon().get().getName();
		assertNotEquals(weapon, replacement);
		assertTrue(without.getGear().get().getResult().getExcluded().stream()
			.anyMatch(e -> e.getReason() == ExcludedItem.Reason.EXCLUDED_BY_CONFIG && e.getName().equals(weapon)));
	}

	@Test
	public void bankItemsAreLeftOutWhenSwitchedOff()
	{
		TaskAdvice withBank = advice("Hill Giants", mid);
		when(config.useBank()).thenReturn(false);
		assertFalse(options(mid).getGear().getStorages().contains(ItemStorage.BANK));
		TaskAdvice carried = advice("Hill Giants", mid);
		boolean changed = false;
		for (CombatStyle style : CombatStyle.values())
		{
			Optional<StyleLoadout> l = carried.getGear().get().getResult().forStyle(style);
			for (EquipmentItem item : l.map(s -> s.getLoadout().getItems().values())
				.orElse(ImmutableSet.of()))
			{
				// Owned ids map to their stat record (a charged glory counts as the glory record).
				assertTrue(style + " uses " + item.getName() + " from the bank", mid.getItems().itemIds().stream()
					.filter(id -> data.equipment(id).map(EquipmentItem::getCanonicalId).orElse(-1) == item.getId())
					.anyMatch(id -> mid.getItems().storagesOf(id).stream().anyMatch(s -> s != ItemStorage.BANK)));
			}
			changed |= !l.equals(withBank.getGear().get().getResult().forStyle(style));
		}
		assertTrue("positive control: mid-main's banked gear mattered somewhere", changed);
	}

	@Test
	public void quantityThresholdsMapAndNeverDropBelowOne()
	{
		when(config.minAmmo()).thenReturn(500);
		when(config.minCasts()).thenReturn(0);
		AdviceOptions o = options(mid);
		assertEquals(500, o.getGear().getMinAmmo());
		assertEquals(1, o.getGear().getMinCasts());
	}

	@Test
	public void unconfirmedRequirementItemsAreOfferedWhenAllowed()
	{
		assertTrue("maxed-main owns items with conflicting requirements",
			advice("Hill Giants", maxed).hasWarning(AdviceWarning.Kind.ITEMS_SKIPPED));
		when(config.unconfirmedRequirements()).thenReturn(true);
		TaskAdvice allowed = advice("Hill Giants", maxed);
		assertFalse(allowed.hasWarning(AdviceWarning.Kind.ITEMS_SKIPPED));
		assertTrue(allowed.getGear().get().getResult().getExcluded().stream()
			.noneMatch(e -> e.getReason() == ExcludedItem.Reason.UNKNOWN_REQUIREMENTS));
	}

	@Test
	public void wildernessToggleUnlocksWildernessOnlyTasks()
	{
		SlayerTaskDef def = data.tasks().stream()
			.filter(t -> t.getMasters().isEmpty() || t.getMasters().stream()
				.anyMatch(m -> m.getMaster() != SlayerMaster.KRYSTILIA && m.getMaster() != SlayerMaster.KONAR))
			.filter(t -> !data.locations(t.getKey()).isEmpty()
				&& data.locations(t.getKey()).stream().allMatch(Location::isWilderness))
			.findFirst().orElseThrow(() -> new AssertionError("no Wilderness-only task in the data"));
		SlayerTask task = AdviceFixtures.assigned(def);
		Optional<LocationChoice> off = advice(task, maxed).getLocation();
		assertFalse(def.getName(), off.flatMap(LocationChoice::getChosen).isPresent());
		when(config.wilderness()).thenReturn(true);
		LocationChoice on = advice(task, maxed).getLocation().get();
		assertTrue(def.getName(), on.getChosen().get().getLocation().isWilderness());
		assertTrue("unreachable list explains the switch, named as in the config: " + config.wilderness(),
			off.map(c -> c.getAdvice().getUnreachable().stream().flatMap(u -> u.getMissing().stream())
				.collect(Collectors.joining()).contains("Wilderness locations")).orElse(Boolean.TRUE));
	}
}
