package com.slayercompanion.combat.effects;

import com.slayercompanion.combat.Loadout;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.Monster;
import static com.slayercompanion.combat.effects.EffectTestSupport.casting;
import static com.slayercompanion.combat.effects.EffectTestSupport.data;
import static com.slayercompanion.combat.effects.EffectTestSupport.item;
import static com.slayercompanion.combat.effects.EffectTestSupport.loadout;
import static com.slayercompanion.combat.effects.EffectTestSupport.monster;
import static com.slayercompanion.combat.effects.EffectTestSupport.spell;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * {@link DamageRules#canDamage}, the optimiser's hard constraint.
 */
public class DamageRulesTest
{
	private static final EquipmentItem WHIP = item("Abyssal whip");
	private static final EquipmentItem RCB = item("Rune crossbow");
	private static final EquipmentItem FIRE_STAFF = item("Staff of fire");
	private static final Loadout WHIP_SLASH = loadout(AttackType.SLASH, WHIP);
	private static final Loadout RCB_RUNITE = loadout(AttackType.RANGED, RCB, item("Runite bolts", "Unpoisoned"));
	private static final Loadout FIRE_SURGE = casting(spell("Fire Surge"), FIRE_STAFF);

	@Test
	public void ordinaryMonstersTakeEverything()
	{
		Monster demon = monster("abyssal-demon#standard");
		assertTrue(DamageRules.canDamage(WHIP_SLASH, demon));
		assertTrue(DamageRules.canDamage(RCB_RUNITE, demon));
		assertTrue(DamageRules.canDamage(FIRE_SURGE, demon));
	}

	@Test
	public void leafyNeedsLeafBladesBroadAmmoOrMagicDart()
	{
		Monster kurask = monster("kurask#normal");
		assertFalse(DamageRules.canDamage(WHIP_SLASH, kurask));
		assertFalse(DamageRules.canDamage(RCB_RUNITE, kurask));
		assertFalse(DamageRules.canDamage(FIRE_SURGE, kurask));
		assertTrue(DamageRules.canDamage(loadout(AttackType.STAB, item("Leaf-bladed spear")), kurask));
		assertTrue(DamageRules.canDamage(loadout(AttackType.STAB, item("Leaf-bladed sword")), kurask));
		assertTrue(DamageRules.canDamage(loadout(AttackType.SLASH, item("Leaf-bladed battleaxe")), kurask));
		assertTrue(DamageRules.canDamage(loadout(AttackType.RANGED, RCB, item("Broad bolts")), kurask));
		assertTrue(DamageRules.canDamage(loadout(AttackType.RANGED, item("Magic shortbow"), item("Broad arrows")), kurask));
		assertFalse("thrown weapons do not fire the ammo", DamageRules.canDamage(loadout(AttackType.RANGED,
			item("Rune knife", "Unpoisoned"), item("Broad arrows")), kurask));
		assertTrue(DamageRules.canDamage(casting(spell("Magic Dart"), item("Slayer's staff")), kurask));
	}

	@Test
	public void flyingMonstersOnlyTakeHalberdMelee()
	{
		Monster aviansie = monster("aviansie#level-131");
		assertFalse(DamageRules.canDamage(WHIP_SLASH, aviansie));
		assertTrue(DamageRules.canDamage(loadout(AttackType.SLASH, item("Dragon halberd")), aviansie));
		assertTrue(DamageRules.canDamage(RCB_RUNITE, aviansie));
		assertTrue(DamageRules.canDamage(FIRE_SURGE, aviansie));
	}

	@Test
	public void namedImmunities()
	{
		assertFalse(DamageRules.canDamage(WHIP_SLASH, monster("kraken#kraken")));
		assertFalse(DamageRules.canDamage(WHIP_SLASH, monster("cave-kraken#cave-kraken")));
		assertTrue(DamageRules.canDamage(RCB_RUNITE, monster("cave-kraken#cave-kraken")));
		assertFalse(DamageRules.canDamage(WHIP_SLASH, monster("zulrah#serpentine")));
		assertTrue(DamageRules.canDamage(loadout(AttackType.SLASH, item("Dragon halberd")), monster("zulrah#serpentine")));
		assertFalse(DamageRules.canDamage(RCB_RUNITE, monster("dusk#first-form")));
		assertFalse(DamageRules.canDamage(FIRE_SURGE, monster("dusk#first-form")));
		assertTrue(DamageRules.canDamage(WHIP_SLASH, monster("dusk#first-form")));
		assertFalse(DamageRules.canDamage(RCB_RUNITE, monster("cyclops#level-106")));
		assertTrue(DamageRules.canDamage(WHIP_SLASH, monster("cyclops#level-106")));
		for (String name : DamageRules.IMMUNE_STYLES.keySet())
		{
			assertTrue("no monster named " + name, data().monsters().stream().anyMatch(m -> m.getName().equals(name)));
		}
	}

	@Test
	public void vampyresByTier()
	{
		Monster tier1 = monster("vampyre-juvenile#darkmeyer");
		Monster tier2 = monster("vampyre-juvinate#level-50-in-aid-of-the-myreque");
		Monster tier3 = monster("vyrewatch#level-105");
		EquipmentItem aid = item("Efaritay's aid");
		Loadout silverlight = loadout(AttackType.SLASH, item("Silverlight", "Normal"));
		Loadout flail = loadout(AttackType.CRUSH, item("Ivandis flail"));
		assertTrue(DamageRules.canDamage(WHIP_SLASH, tier1));
		assertTrue(DamageRules.canDamage(RCB_RUNITE, tier1));
		assertFalse(DamageRules.canDamage(WHIP_SLASH, tier2));
		assertTrue(DamageRules.canDamage(loadout(AttackType.SLASH, WHIP, aid), tier2));
		assertTrue(DamageRules.canDamage(silverlight, tier2));
		assertFalse(DamageRules.canDamage(RCB_RUNITE, tier2));
		assertFalse(DamageRules.canDamage(silverlight, tier3));
		assertFalse(DamageRules.canDamage(loadout(AttackType.SLASH, WHIP, aid), tier3));
		assertTrue(DamageRules.canDamage(flail, tier3));
		assertTrue(DamageRules.canDamage(loadout(AttackType.CRUSH, item("Blisterwood flail")), tier3));
		assertFalse("a flail casting spells is not a flail hit", DamageRules.canDamage(
			casting(spell("Fire Surge"), item("Ivandis flail")), tier3));
	}

	@Test
	public void demonbaneSpellsOnlyOnDemons()
	{
		Loadout superior = casting(spell("Superior Demonbane"), FIRE_STAFF);
		assertTrue(DamageRules.canDamage(superior, monster("abyssal-demon#standard")));
		assertFalse(DamageRules.canDamage(superior, monster("blue-dragon#1")));
	}
}
