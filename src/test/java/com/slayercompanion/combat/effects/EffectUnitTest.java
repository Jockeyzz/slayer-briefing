package com.slayercompanion.combat.effects;

import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.combat.WeightedHit;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.Monster;
import static com.slayercompanion.combat.effects.EffectTestSupport.OFF_TASK;
import static com.slayercompanion.combat.effects.EffectTestSupport.ON_TASK;
import static com.slayercompanion.combat.effects.EffectTestSupport.casting;
import static com.slayercompanion.combat.effects.EffectTestSupport.context;
import static com.slayercompanion.combat.effects.EffectTestSupport.item;
import static com.slayercompanion.combat.effects.EffectTestSupport.loadout;
import static com.slayercompanion.combat.effects.EffectTestSupport.monster;
import static com.slayercompanion.combat.effects.EffectTestSupport.postRoll;
import static com.slayercompanion.combat.effects.EffectTestSupport.spell;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * One test per effect: when it applies, its numbers at each stage, and its stacking rule. Numbers are from the wiki
 * pages cited in each effect's Javadoc; the golden tests check the same effects end to end against the oracle.
 */
public class EffectUnitTest
{
	private static final Monster DEMON = monster("abyssal-demon#standard");
	private static final Monster UNDEAD = monster("ankou#level-75");
	private static final Monster DRAGON = monster("blue-dragon#1");
	private static final Monster DUKE = monster("duke-sucellus#post-quest-awake");
	private static final Monster KALPHITE = monster("kalphite-soldier#kalphite-lair");
	private static final Monster KURASK = monster("kurask#normal");
	private static final Monster FIRE_GIANT = monster("fire-giant#level-86");
	private static final Monster VAMPYRE_1 = monster("vampyre-juvenile#darkmeyer");
	private static final Monster VAMPYRE_2 = monster("vampyre-juvinate#level-50-in-aid-of-the-myreque");
	private static final Monster VAMPYRE_3 = monster("vyrewatch#level-105");

	private static final EquipmentItem WHIP = item("Abyssal whip");
	private static final EquipmentItem RCB = item("Rune crossbow");
	private static final EquipmentItem FIRE_STAFF = item("Staff of fire");
	private static final EquipmentItem MASK = item("Black mask", "(10)");
	private static final EquipmentItem MASK_I = item("Black mask (i)", "(10)");

	@Test
	public void voidNeedsTheWholeSetOfTheStyle()
	{
		VoidEffect effect = new VoidEffect();
		EquipmentItem helm = item("Void melee helm", "Normal");
		EquipmentItem top = item("Void knight top", "Normal");
		EquipmentItem robe = item("Void knight robe", "Normal");
		EquipmentItem gloves = item("Void knight gloves", "Normal");
		CombatContext melee = context(loadout(AttackType.SLASH, WHIP, helm, top, robe, gloves), DEMON);
		assertTrue(effect.appliesTo(melee));
		assertEquals(118, effect.effectiveAttackLevel(melee, 108));
		assertEquals(119, effect.effectiveStrengthLevel(melee, 109));
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, WHIP, helm, top, robe), DEMON)));
		// The melee helm does not make a ranged set.
		assertFalse(effect.appliesTo(context(loadout(AttackType.RANGED, RCB, helm, top, robe, gloves), DEMON)));

		EquipmentItem rangerHelm = item("Void ranger helm", "Normal");
		EquipmentItem eliteTop = item("Elite void top", "Normal");
		EquipmentItem eliteRobe = item("Elite void robe", "Normal");
		CombatContext ranged = context(loadout(AttackType.RANGED, RCB, rangerHelm, eliteTop, eliteRobe, gloves), DEMON);
		assertTrue(effect.appliesTo(ranged));
		assertEquals(117, effect.effectiveAttackLevel(ranged, 107));
		assertEquals("elite: 1.125", 120, effect.effectiveStrengthLevel(ranged, 107));

		CombatContext magic = context(casting(spell("Fire Surge"), FIRE_STAFF, item("Void mage helm", "Normal"), eliteTop,
			eliteRobe, gloves), DEMON);
		assertEquals(156, effect.effectiveAttackLevel(magic, 108));
		assertEquals(50, effect.magicDamagePermille(magic));
		assertEquals(0, effect.magicDamagePermille(context(casting(spell("Fire Surge"), FIRE_STAFF,
			item("Void mage helm", "Normal"), top, robe, gloves), DEMON)));
	}

	@Test
	public void salveBoostsUndeadByTierAndStyle()
	{
		SalveEffect effect = new SalveEffect();
		CombatContext salveRanged = context(loadout(AttackType.RANGED, RCB, item("Salve amulet")), UNDEAD);
		assertFalse("plain salve is melee only", effect.appliesTo(salveRanged));
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, WHIP, item("Salve amulet")), DEMON)));

		CombatContext salve = context(loadout(AttackType.SLASH, WHIP, item("Salve amulet")), UNDEAD);
		assertEquals(7000, effect.attackRoll(salve, 6000));
		assertEquals(35, effect.maxHit(salve, 30, 30));
		CombatContext salveE = context(loadout(AttackType.SLASH, WHIP, item("Salve amulet (e)")), UNDEAD);
		assertEquals(36, effect.maxHit(salveE, 30, 30));

		CombatContext salveIRanged = context(loadout(AttackType.RANGED, RCB, item("Salve amulet(i)")), UNDEAD);
		assertTrue(effect.appliesTo(salveIRanged));
		assertEquals(35, effect.maxHit(salveIRanged, 30, 30));
		CombatContext salveIMagic = context(casting(spell("Fire Surge"), FIRE_STAFF, item("Salve amulet(i)")), UNDEAD);
		assertEquals(6900, effect.attackRoll(salveIMagic, 6000));
		assertEquals(150, effect.magicDamagePermille(salveIMagic));
		assertEquals("magic damage is in the pool, not a multiplier", 30, effect.maxHit(salveIMagic, 30, 30));
		CombatContext salveEIMagic = context(casting(spell("Fire Surge"), FIRE_STAFF, item("Salve amulet(ei)")), UNDEAD);
		assertEquals(7200, effect.attackRoll(salveEIMagic, 6000));
		assertEquals(200, effect.magicDamagePermille(salveEIMagic));
	}

	@Test
	public void slayerHelmetOnTaskAndNotWithSalve()
	{
		SlayerHelmetEffect effect = new SlayerHelmetEffect();
		CombatContext melee = context(loadout(AttackType.SLASH, WHIP, MASK), DEMON, ON_TASK);
		assertTrue(effect.appliesTo(melee));
		assertEquals(7000, effect.attackRoll(melee, 6000));
		assertEquals(35, effect.maxHit(melee, 30, 30));
		assertFalse("off task", effect.appliesTo(context(loadout(AttackType.SLASH, WHIP, MASK), DEMON, OFF_TASK)));
		assertFalse("not imbued: melee only", effect.appliesTo(context(loadout(AttackType.RANGED, RCB, MASK), DEMON,
			ON_TASK)));

		CombatContext ranged = context(loadout(AttackType.RANGED, RCB, MASK_I), DEMON, ON_TASK);
		assertEquals(6900, effect.attackRoll(ranged, 6000));
		assertEquals("ranged damage goes to the pool", 30, effect.maxHit(ranged, 30, 30));
		assertEquals(15, effect.rangedDamagePercent(ranged));
		CombatContext magic = context(casting(spell("Fire Surge"), FIRE_STAFF, MASK_I), DEMON, ON_TASK);
		assertEquals(34, effect.maxHit(magic, 30, 30));

		// The salve wins where it boosts the attack; a melee-only salve leaves the imbued helmet's ranged bonus.
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, WHIP, MASK, item("Salve amulet")), UNDEAD,
			ON_TASK)));
		assertTrue(effect.appliesTo(context(loadout(AttackType.RANGED, RCB, MASK_I, item("Salve amulet")), UNDEAD,
			ON_TASK)));
		assertFalse(effect.appliesTo(context(loadout(AttackType.RANGED, RCB, MASK_I, item("Salve amulet(i)")), UNDEAD,
			ON_TASK)));
	}

	@Test
	public void rangedDamageBonusesAddUp()
	{
		SlayerHelmetEffect helmet = new SlayerHelmetEffect();
		DragonbaneEffect dragonbane = new DragonbaneEffect();
		RangedDamagePoolEffect pool = new RangedDamagePoolEffect(helmet, dragonbane, new DemonbaneEffect(),
			new WildernessWeaponEffect());
		CombatContext dhcb = context(loadout(AttackType.RANGED, item("Dragon hunter crossbow"), MASK_I), DRAGON, ON_TASK);
		assertTrue(pool.appliesTo(dhcb));
		// 1 + 0.15 + 0.25, not 1.15 * 1.25: floor(40 * 1.40) = 56 (multiplied would be 57).
		assertEquals(56, pool.maxHit(dhcb, 40, 40));
		assertEquals(50, pool.maxHit(context(loadout(AttackType.RANGED, item("Dragon hunter crossbow")), DRAGON,
			OFF_TASK), 40, 40));
		assertFalse(pool.appliesTo(context(loadout(AttackType.RANGED, RCB), DRAGON, ON_TASK)));
		assertFalse("melee never", pool.appliesTo(context(loadout(AttackType.SLASH, WHIP, MASK_I), DRAGON, ON_TASK)));
	}

	@Test
	public void twistedBowScalesWithTargetMagic()
	{
		assertEquals(140, TwistedBowEffect.accuracyPercent(250));
		assertEquals(215, TwistedBowEffect.damagePercent(250));
		// Low Magic: 140 + 0 - (0 - 100)^2 / 100 = 40% accuracy; 250 + 0 - 196 = 54%... floor of each term.
		assertEquals(40, TwistedBowEffect.accuracyPercent(1));
		assertEquals(54, TwistedBowEffect.damagePercent(1));
		TwistedBowEffect effect = new TwistedBowEffect();
		EquipmentItem tbow = item("Twisted bow");
		CombatContext zuk = context(loadout(AttackType.RANGED, tbow), monster("tzkal-zuk#normal"));
		// max(150 Magic, 550 magic attack) is capped at 250.
		assertEquals(140 * 100, effect.attackRoll(zuk, 100 * 100));
		CombatContext olmRoom = context(loadout(AttackType.RANGED, tbow), monster("skeletal-mystic#normal"));
		assertEquals("CoX cap 350 does not bind at 140 Magic", TwistedBowEffect.damagePercent(140),
			effect.maxHit(olmRoom, 100, 100));
	}

	@Test
	public void crystalArmourPiecesAddUpWithCrystalBowsOnly()
	{
		CrystalArmourEffect effect = new CrystalArmourEffect();
		EquipmentItem bowfa = item("Bow of Faerdhinen", "Charged");
		EquipmentItem helm = item("Crystal helm", "Active");
		EquipmentItem body = item("Crystal body", "Active");
		EquipmentItem legs = item("Crystal legs", "Active");
		CombatContext full = context(loadout(AttackType.RANGED, bowfa, helm, body, legs), DEMON);
		assertEquals(13000, effect.attackRoll(full, 10000));
		assertEquals(46, effect.maxHit(full, 40, 40));
		CombatContext bodyLegs = context(loadout(AttackType.RANGED, bowfa, body, legs), DEMON);
		assertEquals(45, effect.maxHit(bodyLegs, 40, 40));
		assertFalse(effect.appliesTo(context(loadout(AttackType.RANGED, bowfa), DEMON)));
		assertFalse(effect.appliesTo(context(loadout(AttackType.RANGED, RCB, helm, body, legs), DEMON)));
	}

	@Test
	public void inquisitorIsCrushOnly()
	{
		InquisitorEffect effect = new InquisitorEffect();
		EquipmentItem maul = item("Elder maul");
		CombatContext full = context(loadout(AttackType.CRUSH, maul, item("Inquisitor's great helm"),
			item("Inquisitor's hauberk"), item("Inquisitor's plateskirt")), DEMON);
		assertEquals(10250, effect.attackRoll(full, 10000));
		assertEquals(51, effect.maxHit(full, 50, 50));
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, WHIP, item("Inquisitor's hauberk")), DEMON)));
	}

	@Test
	public void obsidianSetAndNecklaceAddToThirtyPercent()
	{
		ObsidianEffect effect = new ObsidianEffect();
		EquipmentItem ketom = item("Tzhaar-ket-om");
		EquipmentItem helm = item("Obsidian helmet");
		EquipmentItem body = item("Obsidian platebody");
		EquipmentItem legs = item("Obsidian platelegs");
		EquipmentItem necklace = item("Berserker necklace");
		CombatContext both = context(loadout(AttackType.CRUSH, ketom, helm, body, legs, necklace), DEMON);
		assertEquals(22, effect.maxHit(both, 17, 17));
		assertEquals(11000, effect.attackRoll(both, 10000));
		CombatContext necklaceOnly = context(loadout(AttackType.CRUSH, ketom, necklace), DEMON);
		assertEquals(10000, effect.attackRoll(necklaceOnly, 10000));
		assertEquals(36, effect.maxHit(necklaceOnly, 30, 30));
		assertFalse("set needs all three", effect.appliesTo(context(loadout(AttackType.CRUSH, ketom, helm, body), DEMON)));
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, WHIP, helm, body, legs, necklace), DEMON)));
	}

	@Test
	public void demonbaneScalesWithVulnerability()
	{
		DemonbaneEffect effect = new DemonbaneEffect();
		CombatContext ember = context(loadout(AttackType.SLASH, item("Emberlight")), DEMON);
		assertEquals(17000, effect.attackRoll(ember, 10000));
		assertEquals(17, effect.maxHit(ember, 10, 10));
		CombatContext emberDuke = context(loadout(AttackType.SLASH, item("Emberlight")), DUKE);
		assertEquals("70% vulnerability: 49%", 14900, effect.attackRoll(emberDuke, 10000));
		CombatContext darklight = context(loadout(AttackType.SLASH, item("Darklight")), DEMON);
		assertEquals(16000, effect.attackRoll(darklight, 10000));
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, item("Emberlight")), DRAGON)));
		CombatContext scorching = context(loadout(AttackType.RANGED, item("Scorching bow")), DEMON);
		assertEquals(30, effect.rangedDamagePercent(scorching));
		assertEquals("ranged damage goes to the pool", 40, effect.maxHit(scorching, 40, 40));
		assertEquals(13000, effect.attackRoll(scorching, 10000));
	}

	@Test
	public void dragonbaneByStyle()
	{
		DragonbaneEffect effect = new DragonbaneEffect();
		CombatContext lance = context(loadout(AttackType.STAB, item("Dragon hunter lance")), DRAGON);
		assertEquals(12000, effect.attackRoll(lance, 10000));
		assertEquals(36, effect.maxHit(lance, 30, 30));
		CombatContext wand = context(casting(spell("Fire Surge"), item("Dragon hunter wand")), DRAGON);
		assertEquals(17500, effect.attackRoll(wand, 10000));
		assertEquals(42, effect.maxHit(wand, 30, 30));
		CombatContext dhcb = context(loadout(AttackType.RANGED, item("Dragon hunter crossbow")), DRAGON);
		assertEquals(13000, effect.attackRoll(dhcb, 10000));
		assertEquals(25, effect.rangedDamagePercent(dhcb));
		assertFalse(effect.appliesTo(context(loadout(AttackType.STAB, item("Dragon hunter lance")), DEMON)));
		assertFalse("the lance does nothing for spells", effect.appliesTo(context(casting(spell("Fire Surge"),
			FIRE_STAFF), DRAGON)));
	}

	@Test
	public void leafBladedBattleaxeOnLeafyOnly()
	{
		LeafBladedBattleaxeEffect effect = new LeafBladedBattleaxeEffect();
		EquipmentItem axe = item("Leaf-bladed battleaxe");
		CombatContext kurask = context(loadout(AttackType.SLASH, axe), KURASK);
		assertTrue(effect.appliesTo(kurask));
		assertEquals(47, effect.maxHit(kurask, 40, 40));
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, axe), DEMON)));
	}

	@Test
	public void kerisAddsAThirdAndSometimesTriples()
	{
		KerisEffect effect = new KerisEffect();
		CombatContext c = context(loadout(AttackType.STAB, item("Keris", "Unpoisoned")), KALPHITE);
		assertTrue(effect.appliesTo(c));
		assertEquals(39, effect.maxHit(c, 30, 30));
		List<WeightedHit> hits = postRoll(effect, c, 10);
		assertEquals(2, hits.size());
		assertEquals(50.0 / 51, hits.get(0).getProbability(), 1e-12);
		assertEquals(10, hits.get(0).getDamage());
		assertEquals(1.0 / 51, hits.get(1).getProbability(), 1e-12);
		assertEquals(30, hits.get(1).getDamage());
		assertFalse(effect.appliesTo(context(loadout(AttackType.STAB, item("Keris", "Unpoisoned")), DEMON)));
	}

	@Test
	public void vampyreGearByTier()
	{
		VampyreEffect effect = new VampyreEffect();
		EquipmentItem blisterwood = item("Blisterwood flail");
		EquipmentItem efaritay = item("Efaritay's aid");
		CombatContext flail = context(loadout(AttackType.CRUSH, blisterwood), VAMPYRE_3);
		assertEquals(10500, effect.attackRoll(flail, 10000));
		assertEquals(25, effect.maxHit(flail, 20, 20));
		CombatContext flailAid = context(loadout(AttackType.CRUSH, blisterwood, efaritay), VAMPYRE_3);
		assertEquals(12075, effect.attackRoll(flailAid, 10000));
		assertEquals(27, effect.maxHit(flailAid, 20, 20));
		CombatContext ivandis = context(loadout(AttackType.CRUSH, item("Ivandis flail")), VAMPYRE_2);
		assertEquals(24, effect.maxHit(ivandis, 20, 20));

		// Regular weapon with Efaritay's aid: half damage against tier 2, +10% against tier 1.
		CombatContext whipTier2 = context(loadout(AttackType.SLASH, WHIP, efaritay), VAMPYRE_2);
		assertEquals(20, effect.maxHit(whipTier2, 20, 20));
		assertEquals(5, postRoll(effect, whipTier2, 11).get(0).getDamage());
		CombatContext whipTier1 = context(loadout(AttackType.SLASH, WHIP, efaritay), VAMPYRE_1);
		assertEquals(22, effect.maxHit(whipTier1, 20, 20));
		assertEquals(11, postRoll(effect, whipTier1, 11).get(0).getDamage());
		// Silverlight: +10% against tier 1 on its own, both bonuses with Efaritay's aid.
		CombatContext silverlight = context(loadout(AttackType.SLASH, item("Silverlight", "Normal")), VAMPYRE_1);
		assertEquals(22, effect.maxHit(silverlight, 20, 20));
		CombatContext silverlightAid = context(loadout(AttackType.SLASH, item("Silverlight", "Normal"), efaritay),
			VAMPYRE_1);
		assertEquals(24, effect.maxHit(silverlightAid, 20, 20));
		assertFalse(effect.appliesTo(context(loadout(AttackType.SLASH, WHIP), VAMPYRE_1)));
	}

	@Test
	public void wildernessWeaponsOnlyInTheWilderness()
	{
		WildernessWeaponEffect effect = new WildernessWeaponEffect();
		Loadout viggora = loadout(AttackType.CRUSH, item("Viggora's chainmace", "Charged"));
		assertFalse(effect.appliesTo(context(viggora, DEMON, OFF_TASK)));
		CombatContext wild = context(viggora, DEMON, OFF_TASK.withInWilderness(true));
		assertTrue(effect.appliesTo(wild));
		assertEquals(15000, effect.attackRoll(wild, 10000));
		assertEquals(45, effect.maxHit(wild, 30, 30));
		CombatContext craws = context(loadout(AttackType.RANGED, item("Craw's bow", "Charged")), DEMON,
			OFF_TASK.withInWilderness(true));
		assertEquals(50, effect.rangedDamagePercent(craws));
		assertEquals("bow damage goes to the pool", 30, effect.maxHit(craws, 30, 30));
	}

	@Test
	public void chaosGauntletsOnBoltSpells()
	{
		ChaosGauntletsEffect effect = new ChaosGauntletsEffect();
		EquipmentItem gauntlets = item("Chaos gauntlets");
		CombatContext bolt = context(casting(spell("Fire Bolt"), FIRE_STAFF, gauntlets), DEMON);
		assertTrue(effect.appliesTo(bolt));
		assertEquals(15, effect.magicBaseMaxHit(bolt, 12));
		assertFalse(effect.appliesTo(context(casting(spell("Fire Surge"), FIRE_STAFF, gauntlets), DEMON)));
	}

	@Test
	public void smokeStaffOnStandardSpellsOnly()
	{
		SmokeStaffEffect effect = new SmokeStaffEffect();
		EquipmentItem smoke = item("Smoke battlestaff");
		CombatContext surge = context(casting(spell("Fire Surge"), smoke), DEMON);
		assertTrue(effect.appliesTo(surge));
		assertEquals(11000, effect.attackRoll(surge, 10000));
		assertEquals(100, effect.magicDamagePermille(surge));
		assertFalse(effect.appliesTo(context(casting(spell("Ice Barrage"), smoke), DEMON)));
	}

	@Test
	public void slayersStaffImprovesMagicDartOnTask()
	{
		SlayersStaffEffect effect = new SlayersStaffEffect();
		Loadout dart = casting(spell("Magic Dart"), item("Slayer's staff (e)"));
		CombatContext onTask = context(dart, DEMON, ON_TASK);
		assertTrue(effect.appliesTo(onTask));
		assertEquals(99 / 6 + 13, effect.magicBaseMaxHit(onTask, 19));
		assertFalse(effect.appliesTo(context(dart, DEMON, OFF_TASK)));
		assertFalse(effect.appliesTo(context(casting(spell("Magic Dart"), item("Slayer's staff")), DEMON, ON_TASK)));
	}

	@Test
	public void elementalWeaknessAddsAShareOfTheBase()
	{
		ElementalWeaknessEffect effect = new ElementalWeaknessEffect();
		CombatContext water = context(casting(spell("Water Surge"), item("Staff of water")), FIRE_GIANT);
		assertTrue(effect.appliesTo(water));
		// Fire giant: 100% water weakness. The bonus is a share of the unmodified base, added after multipliers.
		assertEquals(24, effect.maxHit(water, 30, 24) - 30);
		assertEquals(8000, effect.attackRollBonus(water, 8000));
		assertFalse("wrong element", effect.appliesTo(context(casting(spell("Fire Surge"), FIRE_STAFF), FIRE_GIANT)));
		assertFalse("not standard spellbook", effect.appliesTo(context(casting(spell("Ice Barrage"),
			item("Ancient staff")), FIRE_GIANT)));
		assertFalse("powered staves", effect.appliesTo(context(loadout(AttackType.MAGIC,
			item("Trident of the Seas", "Charged")), FIRE_GIANT)));
	}

	@Test
	public void tomesMatchTheirElement()
	{
		TomeEffect effect = new TomeEffect();
		CombatContext fire = context(casting(spell("Fire Surge"), FIRE_STAFF, item("Tome of Fire", "Charged")), DEMON);
		assertTrue(effect.appliesTo(fire));
		assertEquals(33, effect.maxHit(fire, 30, 24));
		assertEquals("fire tome: no accuracy", 10000, effect.attackRoll(fire, 10000));
		CombatContext water = context(casting(spell("Water Surge"), item("Staff of water"),
			item("Tome of Water", "Charged")), DEMON);
		assertEquals(12000, effect.attackRoll(water, 10000));
		assertFalse(effect.appliesTo(context(casting(spell("Water Surge"), item("Staff of water"),
			item("Tome of Fire", "Charged")), DEMON)));
		assertFalse("ice spells are not standard-book water spells", effect.appliesTo(context(casting(
			spell("Ice Barrage"), item("Ancient staff"), item("Tome of Water", "Charged")), DEMON)));
	}

	@Test
	public void demonbaneSpellsAgainstDemons()
	{
		DemonbaneSpellEffect effect = new DemonbaneSpellEffect();
		CombatContext c = context(casting(spell("Superior Demonbane"), FIRE_STAFF), DEMON);
		assertTrue(effect.appliesTo(c));
		assertEquals(12000, effect.attackRoll(c, 10000));
		assertEquals(11400, effect.attackRoll(context(casting(spell("Superior Demonbane"), FIRE_STAFF), DUKE), 10000));
		assertFalse(effect.appliesTo(context(casting(spell("Superior Demonbane"), FIRE_STAFF), DRAGON)));
	}

	@Test
	public void sanguinestiLifeLeech()
	{
		SanguinestiEffect effect = new SanguinestiEffect();
		CombatContext c = context(loadout(AttackType.MAGIC, item("Sanguinesti staff", "Charged")), DEMON);
		assertTrue(effect.appliesTo(c));
		List<WeightedHit> hits = postRoll(effect, c, 10);
		assertEquals(0.8, hits.get(0).getProbability(), 1e-12);
		assertEquals(10, hits.get(0).getDamage());
		assertEquals(0.2, hits.get(1).getProbability(), 1e-12);
		assertEquals(18, hits.get(1).getDamage());
		assertFalse(effect.appliesTo(context(loadout(AttackType.MAGIC, item("Trident of the Seas", "Charged")), DEMON)));
	}

	@Test
	public void damageReductions()
	{
		DamageReductionEffect effect = new DamageReductionEffect();
		CombatContext zogreWhip = context(loadout(AttackType.SLASH, WHIP), monster("zogre"));
		assertEquals(6, postRoll(effect, zogreWhip, 25).get(0).getDamage());
		assertEquals(0, postRoll(effect, zogreWhip, 3).get(0).getDamage());
		CombatContext crumble = context(casting(spell("Crumble Undead"), FIRE_STAFF), monster("zogre"));
		assertEquals(7, postRoll(effect, crumble, 15).get(0).getDamage());
		CombatContext krakenRanged = context(loadout(AttackType.RANGED, RCB), monster("kraken#kraken"));
		assertEquals(4, postRoll(effect, krakenRanged, 30).get(0).getDamage());
		assertEquals("floor of 1", 1, postRoll(effect, krakenRanged, 3).get(0).getDamage());
		assertFalse("magic is not reduced", effect.appliesTo(context(casting(spell("Fire Surge"), FIRE_STAFF),
			monster("kraken#kraken"))));
	}

	@Test
	public void immunityZeroesEveryHit()
	{
		ImmunityEffect effect = new ImmunityEffect();
		CombatContext whipKurask = context(loadout(AttackType.SLASH, WHIP), KURASK);
		assertTrue(effect.appliesTo(whipKurask));
		assertEquals(0, postRoll(effect, whipKurask, 25).get(0).getDamage());
		assertFalse(effect.appliesTo(context(loadout(AttackType.STAB, item("Leaf-bladed sword")), KURASK)));
	}
}
