package com.slayercompanion.combat;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.WeaponStyle;
import com.slayercompanion.player.PlayerProfile;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static com.slayercompanion.combat.CombatFixtures.allLevels;
import static com.slayercompanion.combat.CombatFixtures.calculator;
import static com.slayercompanion.combat.CombatFixtures.item;
import static com.slayercompanion.combat.CombatFixtures.loadout;
import static com.slayercompanion.combat.CombatFixtures.monster;
import static com.slayercompanion.combat.CombatFixtures.style;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class DpsCalculatorTest
{
	private static final int WHIP = 4151;
	private static final String ABYSSAL_DEMON = "abyssal-demon#standard";
	private static final PlayerProfile MAXED = allLevels(99);

	@Test
	public void eclipseAtlatlIsUnsupportedRatherThanMiscalculated()
	{
		// https://oldschool.runescape.wiki/w/Eclipse_atlatl: max hit from Strength and melee strength.
		DpsResult r = calculator().calculate(loadout(style("BOW", "Accurate"), item(29000)), MAXED,
			monster(ABYSSAL_DEMON), CombatAssumptions.NONE);
		assertFalse(r.isSupported());
	}

	@Test
	public void whipLashMatchesTheHandCheck()
	{
		// Worked by hand from the wiki formula pages and matched by osrs-dps-calc: max hit 25, rolls 15768 / 12096,
		// DPS 3.2202910286492.
		DpsResult r = calculator().calculate(loadout(style("WHIP", "Lash"), item(WHIP)), MAXED, monster(ABYSSAL_DEMON),
			CombatAssumptions.NONE);
		assertEquals(CombatStyle.MELEE, r.getCombatStyle());
		assertEquals(AttackType.SLASH, r.getAttackType());
		assertEquals(25, r.getMaxHit());
		assertEquals(108, r.getBreakdown().getEffectiveAccuracyLevel());
		assertEquals(108, r.getBreakdown().getEffectiveDamageLevel());
		assertEquals(15768, r.getBreakdown().getAttackRoll());
		assertEquals(12096, r.getBreakdown().getDefenceRoll());
		assertEquals(4, r.getAttackSpeedTicks());
		assertEquals(3.2202910286492, r.getDps(), 1e-12);
		assertEquals(r.getDps() * 4 * 0.6, r.getExpectedHit(), 1e-12);
	}

	@Test
	public void potionAndPrayerApplyBeforeTheStyleBonus()
	{
		// Super combat at 99 -> 118; Piety: floor(118 * 1.23) = 145 strength, floor(118 * 1.20) = 141 attack;
		// Lash adds 1 each, plus 8.
		DpsResult r = calculator().calculate(loadout(style("WHIP", "Lash"), item(WHIP)), MAXED, monster(ABYSSAL_DEMON),
			CombatAssumptions.of(ImmutableList.of(Potion.SUPER_COMBAT), ImmutableList.of(Prayer.PIETY)));
		assertEquals(141 + 1 + 8, r.getBreakdown().getEffectiveAccuracyLevel());
		assertEquals(145 + 1 + 8, r.getBreakdown().getEffectiveDamageLevel());
		assertEquals((154 * 146 + 320) / 640, r.getMaxHit());
	}

	@Test
	public void unarmedAttacksEveryFourTicks()
	{
		DpsResult r = calculator().calculate(loadout(style("UNARMED", "Punch")), MAXED, monster(ABYSSAL_DEMON),
			CombatAssumptions.NONE);
		assertEquals(4, r.getAttackSpeedTicks());
		assertEquals(AttackType.CRUSH, r.getAttackType());
	}

	@Test
	public void rapidIsOneTickFaster()
	{
		EquipmentItem bow = item(861);
		EquipmentItem arrows = item(892);
		int accurate = calculator().calculate(loadout(style("BOW", "Accurate"), bow, arrows), MAXED,
			monster(ABYSSAL_DEMON), CombatAssumptions.NONE).getAttackSpeedTicks();
		int rapid = calculator().calculate(loadout(style("BOW", "Rapid"), bow, arrows), MAXED,
			monster(ABYSSAL_DEMON), CombatAssumptions.NONE).getAttackSpeedTicks();
		assertEquals(bow.getSpeed(), accurate);
		assertEquals(bow.getSpeed() - 1, rapid);
	}

	@Test
	public void thrownWeaponsIgnoreArrowsInTheAmmoSlot()
	{
		WeaponStyle rapid = style("THROWN", "Rapid");
		Monster demon = monster(ABYSSAL_DEMON);
		DpsResult bare = calculator().calculate(loadout(rapid, item(868)), MAXED, demon, CombatAssumptions.NONE);
		DpsResult withArrows = calculator().calculate(loadout(rapid, item(868), item(892)), MAXED, demon,
			CombatAssumptions.NONE);
		assertEquals(bare.getMaxHit(), withArrows.getMaxHit());
		assertEquals(24, withArrows.getBreakdown().getDamageBonus());
	}

	@Test
	public void flatArmourChangesEveryMeleeAndRangedHit()
	{
		WeaponStyle lash = style("WHIP", "Lash");
		Monster plain = CombatFixtures.withDefence(monster(ABYSSAL_DEMON), 135, 1, 20, 0);
		DpsResult base = calculator().calculate(loadout(lash, item(WHIP)), MAXED, plain, CombatAssumptions.NONE);

		DpsResult negative = calculator().calculate(loadout(lash, item(WHIP)), MAXED,
			CombatFixtures.withDefence(plain, 135, 1, 20, -2), CombatAssumptions.NONE);
		assertEquals(base.getMaxHit() + 2, negative.getMaxHit());
		// Every successful hit gains exactly 2, including a 0 pushed up to 1.
		assertEquals(base.getExpectedHit() + 2 * base.getAccuracy(), negative.getExpectedHit(), 1e-9);

		DpsResult huge = calculator().calculate(loadout(lash, item(WHIP)), MAXED,
			CombatFixtures.withDefence(plain, 135, 1, 20, 100), CombatAssumptions.NONE);
		assertEquals(0, huge.getMaxHit());
		assertEquals(0, huge.getDps(), 0);
	}

	@Test
	public void magicIgnoresFlatArmour()
	{
		Monster plain = CombatFixtures.withDefence(monster(ABYSSAL_DEMON), 135, 1, 20, 0);
		Monster armoured = CombatFixtures.withDefence(plain, 135, 1, 20, 5);
		Loadout trident = loadout(style("POWERED_STAFF", "Accurate"), item(11905));
		assertEquals(calculator().calculate(trident, MAXED, plain, CombatAssumptions.NONE).getDps(),
			calculator().calculate(trident, MAXED, armoured, CombatAssumptions.NONE).getDps(), 0);
	}

	@Test
	public void magicDamagePoolIsAdditiveAndFloorsOnce()
	{
		// Fire Surge 24 with +15% equipment magic damage and Augury (+4%): floor(24 * 1.19) = 28.
		EquipmentItem gear = CombatFixtures.bonusItem(EquipmentSlot.NECK, 0, 0, 0, 0, 0, 15.0);
		Spell surge = CombatFixtures.data().spell("Fire Surge").orElseThrow(IllegalStateException::new);
		Loadout l = Loadout.of(slots(item(1387), gear), style("STAFF", "Spell"), Optional.of(surge));
		DpsResult r = calculator().calculate(l, MAXED, monster(ABYSSAL_DEMON),
			CombatAssumptions.of(Collections.emptyList(), ImmutableList.of(Prayer.AUGURY)));
		assertEquals(28, r.getMaxHit());
		assertEquals(5, r.getAttackSpeedTicks());
		assertEquals(190, r.getBreakdown().getDamageBonus());
		// Autocast has no invisible bonus: floor(99 * 1.25) + 9.
		assertEquals(123 + 9, r.getBreakdown().getEffectiveAccuracyLevel());
		// The NPC's Magic level (1), not its Defence, makes the magic defence roll: (1 + 9) * (0 + 64).
		assertEquals(640, r.getBreakdown().getDefenceRoll());
	}

	@Test
	public void unsupportedLoadoutsSayWhy()
	{
		Monster demon = monster(ABYSSAL_DEMON);
		// Uncharged trident: no built-in spell.
		DpsResult uncharged = calculator().calculate(loadout(style("POWERED_STAFF", "Accurate"), item(11908)), MAXED,
			demon, CombatAssumptions.NONE);
		assertFalse(uncharged.isSupported());
		assertEquals(0, uncharged.getDps(), 0);
		// Iban Blast needs Iban's staff.
		Spell iban = CombatFixtures.data().spell("Iban Blast").orElseThrow(IllegalStateException::new);
		DpsResult noStaff = calculator().calculate(Loadout.of(slots(item(1387)), style("STAFF", "Spell"),
			Optional.of(iban)), MAXED, demon, CombatAssumptions.NONE);
		assertFalse(noStaff.isSupported());
		assertTrue(calculator().calculate(Loadout.of(slots(item(1409)), style("STAFF", "Spell"), Optional.of(iban)),
			MAXED, demon, CombatAssumptions.NONE).isSupported());
		// A weapon-slot item without an attack speed.
		EquipmentItem notAWeapon = CombatFixtures.bonusItem(EquipmentSlot.WEAPON, 10, 10, 0, 0, 0, 0);
		assertFalse(calculator().calculate(loadout(style("UNARMED", "Punch"), notAWeapon), MAXED, demon,
			CombatAssumptions.NONE).isSupported());
	}

	@Test(expected = IllegalArgumentException.class)
	public void stylesThatDoNotAttackAreRejected()
	{
		WeaponStyle block = CombatFixtures.data().weaponCategory("BULWARK").orElseThrow(IllegalStateException::new)
			.getStyles().get(1);
		calculator().calculate(loadout(block), MAXED, monster(ABYSSAL_DEMON), CombatAssumptions.NONE);
	}

	@Test(expected = IllegalArgumentException.class)
	public void itemsMustBeInTheirOwnSlot()
	{
		Map<EquipmentSlot, EquipmentItem> wrong = new EnumMap<>(EquipmentSlot.class);
		wrong.put(EquipmentSlot.HEAD, item(WHIP));
		Loadout.of(wrong, style("WHIP", "Lash"), Optional.empty());
	}

	@Test
	public void modifiersHookEveryStageInOrder()
	{
		DpsModifier doubler = new DpsModifier()
		{
			@Override
			public String name()
			{
				return "doubler";
			}

			@Override
			public int effectiveAttackLevel(CombatContext context, int level)
			{
				return level * 2;
			}

			@Override
			public int attackRoll(CombatContext context, int roll)
			{
				return roll + 1;
			}

			@Override
			public int defenceRoll(CombatContext context, int roll)
			{
				return roll * 2;
			}

			@Override
			public int maxHit(CombatContext context, int maxHit, int base)
			{
				return maxHit * 2;
			}

			@Override
			public void postRoll(CombatContext context, WeightedHit hit, List<WeightedHit> out)
			{
				out.add(new WeightedHit(hit.getProbability(), 7));
			}
		};
		List<DpsModifier> modifiers = ImmutableList.of(doubler);
		DpsCalculator calc = new DpsCalculator(CombatFixtures.data().spells(), context -> modifiers);
		DpsResult r = calc.calculate(loadout(style("WHIP", "Lash"), item(WHIP)), MAXED, monster(ABYSSAL_DEMON),
			CombatAssumptions.NONE);
		assertEquals(216, r.getBreakdown().getEffectiveAccuracyLevel());
		assertEquals(216 * 146 + 1, r.getBreakdown().getAttackRoll());
		assertEquals(12096 * 2, r.getBreakdown().getDefenceRoll());
		// The breakdown keeps the pre-modifier max; the result is what a hit can deal (every roll deals 7 here).
		assertEquals(25, r.getBreakdown().getBaseMaxHit());
		assertEquals(7, r.getMaxHit());
		assertEquals(7 * r.getAccuracy(), r.getExpectedHit(), 1e-12);
		assertEquals(ImmutableList.of("doubler"), r.getBreakdown().getModifiers());
	}

	@Test
	public void postRollOutcomesFormADistribution()
	{
		// A proc that triples 1 hit in 4: the expected hit is the weighted mean, the max hit the tripled max.
		DpsModifier proc = new DpsModifier()
		{
			@Override
			public String name()
			{
				return "proc";
			}

			@Override
			public void postRoll(CombatContext context, WeightedHit hit, List<WeightedHit> out)
			{
				out.add(new WeightedHit(hit.getProbability() * 0.75, hit.getDamage()));
				out.add(new WeightedHit(hit.getProbability() * 0.25, hit.getDamage() * 3));
			}
		};
		Loadout whip = loadout(style("WHIP", "Lash"), item(WHIP));
		DpsResult plain = calculator().calculate(whip, MAXED, monster(ABYSSAL_DEMON), CombatAssumptions.NONE);
		DpsResult procs = new DpsCalculator(CombatFixtures.data().spells(), context -> ImmutableList.of(proc))
			.calculate(whip, MAXED, monster(ABYSSAL_DEMON), CombatAssumptions.NONE);
		assertEquals(plain.getMaxHit() * 3, procs.getMaxHit());
		assertEquals(plain.getExpectedHit() * 1.5, procs.getExpectedHit(), 1e-9);
	}

	@Test
	public void negativeFlatArmourDoesNotReviveAZeroHit()
	{
		DpsModifier immune = new DpsModifier()
		{
			@Override
			public String name()
			{
				return "immune";
			}

			@Override
			public void postRoll(CombatContext context, WeightedHit hit, List<WeightedHit> out)
			{
				out.add(new WeightedHit(hit.getProbability(), 0));
			}
		};
		Monster soft = CombatFixtures.withDefence(monster(ABYSSAL_DEMON), 135, 1, 20, -2);
		DpsResult r = new DpsCalculator(CombatFixtures.data().spells(), context -> ImmutableList.of(immune))
			.calculate(loadout(style("WHIP", "Lash"), item(WHIP)), MAXED, soft, CombatAssumptions.NONE);
		assertEquals(0, r.getMaxHit());
		assertEquals(0, r.getDps(), 0);
	}

	private static Map<EquipmentSlot, EquipmentItem> slots(EquipmentItem... items)
	{
		Map<EquipmentSlot, EquipmentItem> map = new EnumMap<>(EquipmentSlot.class);
		for (EquipmentItem i : items)
		{
			map.put(i.getSlot(), i);
		}
		return map;
	}
}
