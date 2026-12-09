package com.slayercompanion.gear;

import static com.slayercompanion.gear.GearTestSupport.MAXED;
import com.slayercompanion.requirement.RequirementStatus;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementContext;
import static com.slayercompanion.gear.GearTestSupport.bank;
import static com.slayercompanion.gear.GearTestSupport.bankBuilder;
import static com.slayercompanion.gear.GearTestSupport.data;
import static com.slayercompanion.gear.GearTestSupport.item;
import static com.slayercompanion.gear.GearTestSupport.request;
import static com.slayercompanion.gear.GearTestSupport.withRunes;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/**
 * One small inventory per rule with an obvious right answer; each result is also checked against the exhaustive
 * search.
 */
public class GearOptimizerTest
{
	private final GearOptimizer optimizer = new GearOptimizer(data());

	private GearResult optimise(GearRequest request)
	{
		GearResult result = optimizer.optimise(request);
		List<Set<Integer>> required = request.getConstraints().getRequired().stream()
			.map(r -> (Set<Integer>) r.getAnyOf()).filter(s -> s.stream().anyMatch(id ->
				CandidatePool.build(data(), request, CandidatePool.rootsOfWorkingVersions(data())).slot(data().item(id).get().getSlot()).stream()
					.anyMatch(c -> c.getId() == id))).collect(Collectors.toList());
		Map<CombatStyle, Double> expected = new BruteForce(data(), request, required).best();
		assertEquals(expected.keySet(), result.getByStyle().keySet());
		expected.forEach((style, dps) -> assertEquals(style.name(), dps,
			result.getByStyle().get(style).getDps().getDps(), 1e-9));
		return result;
	}

	private static EquipmentItem worn(GearResult r, CombatStyle style, EquipmentSlot slot)
	{
		return r.forStyle(style).get().getLoadout().item(slot).orElse(null);
	}

	/**
	 * Fuzzing: Strength 1 with the Halloween scythe gives a max hit of 1, which a drake's flat armour of 2
	 * reduces to 0 (wiki Flat armour). A loadout that cannot deal damage is no loadout, so the advice warns instead.
	 */
	@Test
	public void loadoutThatCannotDealDamageIsNotOffered()
	{
		GearResult r = optimise(request(GearTestSupport.levels(1).build(), bank(item("Scythe (Halloween event)")), "drake").build());
		assertFalse(r.forStyle(CombatStyle.MELEE).isPresent());
		assertFalse(r.getBest().isPresent());
	}

	// ---- interactions (task 4)

	@Test
	public void twoHandedWeaponNeverWearsAShield()
	{
		GearResult r = optimise(request(MAXED, bank(item("Dragon 2h sword"), item("Dragon defender", "Normal"),
			item("Berserker helm")), "cow#1").build());
		assertEquals(item("Dragon 2h sword"), worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
		assertEquals(null, worn(r, CombatStyle.MELEE, EquipmentSlot.SHIELD));
	}

	@Test
	public void oneHandedWeaponAndShieldBeatATwoHanderWhenStronger()
	{
		GearResult r = optimise(request(MAXED, bank(item("Dragon 2h sword"), item("Abyssal whip"),
			item("Dragon defender", "Normal")), "abyssal-demon#standard").build());
		// The defender's strength and slash bonuses beside the whip out-damage the 2h sword here.
		assertEquals(item("Abyssal whip"), worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
		assertEquals(item("Dragon defender", "Normal"), worn(r, CombatStyle.MELEE, EquipmentSlot.SHIELD));
	}

	@Test
	public void fullVoidSetIsWornTogetherOrNotAtAll()
	{
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Void melee helm", "Normal"),
			item("Void knight top", "Normal"), item("Void knight robe", "Normal"), item("Void knight gloves", "Normal")),
			"cow#1").onTask(false).build());
		Loadout melee = r.forStyle(CombatStyle.MELEE).get().getLoadout();
		assertEquals(item("Void melee helm", "Normal"), melee.item(EquipmentSlot.HEAD).orElse(null));
		assertEquals(item("Void knight gloves", "Normal"), melee.item(EquipmentSlot.HANDS).orElse(null));
	}

	@Test
	public void setEffectBeatsPiecesThatEachLoseOnStats()
	{
		// Every void piece is stat-dominated (slash, strength and crush defence) by the plain item in its slot; only the
		// set together is better.
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Void melee helm", "Normal"),
			item("Void knight top", "Normal"), item("Void knight robe", "Normal"), item("Void knight gloves", "Normal"),
			item("Berserker helm"), item("Fighter torso", "Normal"), item("Rune platelegs"), item("Mithril gloves")),
			"cow#1").onTask(false).build());
		assertTrue(modifiers(r, CombatStyle.MELEE).contains("void"));
		assertEquals(item("Void knight gloves", "Normal"), worn(r, CombatStyle.MELEE, EquipmentSlot.HANDS));
	}

	@Test
	public void incompleteVoidSetIsRatedByStatsOnly()
	{
		// Without gloves the set effect cannot apply; the pieces are rated by their stats (brute force agrees).
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Void melee helm", "Normal"),
			item("Void knight top", "Normal"), item("Void knight robe", "Normal"), item("Berserker helm")),
			"cow#1").onTask(false).build());
		assertFalse(modifiers(r, CombatStyle.MELEE).contains("void"));
	}

	@Test
	public void salveReplacesTheSlayerHelmetAgainstUndead()
	{
		// Salve (ei) and the slayer helmet do not stack; the salve's 20% beats the helmet's 7/6.
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Slayer helmet (i)"),
			item("Salve amulet(ei)"), item("Berserker helm")), "ankou#level-75").build());
		assertEquals(item("Salve amulet(ei)"), worn(r, CombatStyle.MELEE, EquipmentSlot.NECK));
		assertTrue(modifiers(r, CombatStyle.MELEE).contains("salve"));
		assertFalse(modifiers(r, CombatStyle.MELEE).contains("slayer helmet"));

		// With an amulet of fury the helmet plus the fury's bonuses can win instead; both answers come from the
		// exhaustive comparison in optimise().
		optimise(request(MAXED, bank(item("Abyssal whip"), item("Slayer helmet (i)"), item("Salve amulet(ei)"),
			item("Amulet of fury"), item("Berserker helm")), "ankou#level-75").build());
	}

	@Test
	public void slayerHelmetOnTaskAgainstTheLiving()
	{
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Slayer helmet (i)"),
			item("Salve amulet(ei)"), item("Amulet of fury"), item("Berserker helm")), "abyssal-demon#standard")
			.build());
		assertEquals(item("Slayer helmet (i)"), worn(r, CombatStyle.MELEE, EquipmentSlot.HEAD));
		assertEquals(item("Amulet of fury"), worn(r, CombatStyle.MELEE, EquipmentSlot.NECK));
	}

	@Test
	public void offTaskTheSlayerHelmetIsJustAHelmet()
	{
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Slayer helmet (i)"),
			item("Berserker helm")), "abyssal-demon#standard").onTask(false).build());
		assertFalse(modifiers(r, CombatStyle.MELEE).contains("slayer helmet"));
	}

	@Test
	public void bowsFireOnlyCompatibleAmmunition()
	{
		// Magic shortbow fires up to amethyst arrows (wiki Bow); dragon arrows need a dark bow or stronger.
		GearResult r = optimise(request(MAXED, bank(item("Magic shortbow"), item("Dragon arrow", "Unpoisoned"),
			item("Rune arrow", "Unpoisoned")), "cow#1").build());
		assertEquals(item("Rune arrow", "Unpoisoned"), worn(r, CombatStyle.RANGED, EquipmentSlot.AMMO));

		r = optimise(request(MAXED, bank(item("Twisted bow"), item("Dragon arrow", "Unpoisoned"),
			item("Rune arrow", "Unpoisoned")), "cow#1").build());
		assertEquals(item("Dragon arrow", "Unpoisoned"), worn(r, CombatStyle.RANGED, EquipmentSlot.AMMO));
	}

	@Test
	public void bowWithoutCompatibleAmmunitionIsNotOffered()
	{
		GearResult r = optimise(request(MAXED, bank(item("Magic shortbow"), item("Runite bolts", "Unpoisoned")),
			"cow#1").build());
		assertFalse(r.forStyle(CombatStyle.RANGED).isPresent());
		assertTrue(excluded(r, item("Magic shortbow").getId(), ExcludedItem.Reason.NO_AMMO));
	}

	@Test
	public void ammunitionBelowTheMinimumIsNotUsed()
	{
		OwnedItems owned = OwnedItems.builder().add(ItemStorage.BANK, item("Magic shortbow").getId(), 1)
			.add(ItemStorage.BANK, item("Rune arrow", "Unpoisoned").getId(), 50).build();
		GearResult r = optimise(request(MAXED, owned, "cow#1").build());
		assertFalse(r.forStyle(CombatStyle.RANGED).isPresent());
		assertTrue(excluded(r, item("Rune arrow", "Unpoisoned").getId(), ExcludedItem.Reason.TOO_FEW));

		r = optimise(request(MAXED, owned, "cow#1").options(GearOptions.builder().minAmmo(50).build()).build());
		assertTrue(r.forStyle(CombatStyle.RANGED).isPresent());
	}

	// ---- magic (task 5)

	@Test
	public void noRunesNoSpells()
	{
		GearResult r = optimise(request(MAXED, bank(item("Mystic fire staff")), "cow#1").build());
		assertFalse(r.forStyle(CombatStyle.MAGIC).isPresent());
	}

	@Test
	public void spellsAreLimitedByMagicLevel()
	{
		PlayerProfile level59 = GearTestSupport.levels(59).spellbook(Optional.of(Spellbook.STANDARD)).build();
		GearResult r = optimise(request(level59, withRunes(bankBuilder(item("Staff of fire"))).build(), "cow#1")
			.build());
		Spell spell = r.forStyle(CombatStyle.MAGIC).get().getLoadout().getSpell().get();
		assertTrue(spell.getName(), spell.getMagicLevel() <= 59);
		assertEquals(Spellbook.STANDARD, spell.getSpellbook());
	}

	@Test
	public void spellsAreLimitedBySpellbook()
	{
		PlayerProfile ancient = GearTestSupport.levels(99).spellbook(Optional.of(Spellbook.ANCIENT))
			.quest(Quest.DESERT_TREASURE_I, QuestState.FINISHED).build();
		GearResult r = optimise(request(ancient, withRunes(bankBuilder(item("Ancient staff"))).build(), "cow#1")
			.build());
		assertEquals(Spellbook.ANCIENT, r.forStyle(CombatStyle.MAGIC).get().getLoadout().getSpell().get()
			.getSpellbook());
	}

	@Test
	public void unknownSpellbookConsidersEveryBookAndSaysSo()
	{
		PlayerProfile unknown = GearTestSupport.levels(99).build();
		GearResult r = optimise(request(unknown, withRunes(bankBuilder(item("Ancient staff"))).build(), "cow#1")
			.build());
		assertTrue(r.forStyle(CombatStyle.MAGIC).isPresent());
		assertFalse(r.getNotes().isEmpty());
	}

	@Test
	public void runeProvidingStaffMakesASpellCastable()
	{
		// Fire Strike: fire, air and mind runes. Air and mind owned, fire only from the staff of fire.
		OwnedItems.Builder owned = OwnedItems.builder().add(ItemStorage.BANK, ItemID.AIRRUNE, 10_000)
			.add(ItemStorage.BANK, ItemID.MINDRUNE, 10_000);
		PlayerProfile level15 = GearTestSupport.levels(15).spellbook(Optional.of(Spellbook.STANDARD)).build();
		owned.add(ItemStorage.BANK, item("Staff of fire").getId(), 1);
		GearResult r = optimise(request(level15, owned.build(), "cow#1").build());
		Loadout magic = r.forStyle(CombatStyle.MAGIC).get().getLoadout();
		assertEquals("Fire Strike", magic.getSpell().get().getName());
		assertEquals(item("Staff of fire"), magic.weapon().get());
	}

	@Test
	public void spellNeedingTheTomesRunesKeepsTheTome()
	{
		// Fire runes only from the tome of fire; Elidinis' ward has better magic bonuses. Araxytes are weak to fire
		// (50%), so a fire spell wins, and it may only be cast with the tome worn.
		OwnedItems owned = OwnedItems.builder().add(ItemStorage.BANK, ItemID.AIRRUNE, 100_000)
			.add(ItemStorage.BANK, ItemID.WRATHRUNE, 100_000).add(ItemStorage.BANK, ItemID.BLOODRUNE, 100_000)
			.add(ItemStorage.BANK, ItemID.DEATHRUNE, 100_000)
			.add(ItemStorage.BANK, item("Tome of Fire", "Charged").getId(), 1)
			.add(ItemStorage.BANK, item("Elidinis' ward (f)").getId(), 1)
			.add(ItemStorage.BANK, item("Staff of air").getId(), 1).build();
		GearResult r = optimise(request(MAXED, owned, "araxyte#level-96").build());
		Loadout magic = r.forStyle(CombatStyle.MAGIC).get().getLoadout();
		assertTrue(new SpellRules(data(), request(MAXED, owned, "araxyte#level-96").build()).castable(
			magic.getSpell().get(), magic.weapon(), magic.item(EquipmentSlot.SHIELD)));
		assertTrue(magic.getSpell().get().getName(), magic.getSpell().get().getName().startsWith("Fire"));
		assertEquals(item("Tome of Fire", "Charged"), magic.item(EquipmentSlot.SHIELD).orElse(null));
	}

	@Test
	public void runeSourceShieldIsWornWhenTheSpellNeedsIt()
	{
		// Ice spells need water runes, owned only through the tome of water, whose damage bonus does not apply to
		// ancient spells; Elidinis' ward would otherwise win the slot.
		PlayerProfile ancient = GearTestSupport.levels(99).spellbook(Optional.of(Spellbook.ANCIENT))
			.quest(Quest.DESERT_TREASURE_I, QuestState.FINISHED).build();
		OwnedItems owned = OwnedItems.builder().add(ItemStorage.BANK, ItemID.BLOODRUNE, 100_000)
			.add(ItemStorage.BANK, ItemID.DEATHRUNE, 100_000).add(ItemStorage.BANK, ItemID.CHAOSRUNE, 100_000)
			.add(ItemStorage.BANK, item("Tome of Water", "Charged").getId(), 1)
			.add(ItemStorage.BANK, item("Elidinis' ward (f)").getId(), 1)
			.add(ItemStorage.BANK, item("Ancient staff").getId(), 1).build();
		GearResult r = optimise(request(ancient, owned, "cow#1").build());
		Loadout magic = r.forStyle(CombatStyle.MAGIC).get().getLoadout();
		assertTrue(magic.getSpell().get().getName(), magic.getSpell().get().getName().startsWith("Ice"));
		assertEquals(item("Tome of Water", "Charged"), magic.item(EquipmentSlot.SHIELD).orElse(null));
	}

	@Test
	public void combinationRunesCountForBothRunes()
	{
		// Smoke runes count as fire and air (wiki Combination runes).
		OwnedItems owned = OwnedItems.builder().add(ItemStorage.BANK, ItemID.SMOKERUNE, 10_000)
			.add(ItemStorage.BANK, ItemID.MINDRUNE, 10_000).build();
		PlayerProfile level15 = GearTestSupport.levels(15).spellbook(Optional.of(Spellbook.STANDARD)).build();
		GearResult r = optimise(request(level15, owned, "cow#1").build());
		assertEquals("Fire Strike", r.forStyle(CombatStyle.MAGIC).get().getLoadout().getSpell().get().getName());
	}

	@Test
	public void noBurstOptionExcludesMultiTargetSpells()
	{
		PlayerProfile ancient = GearTestSupport.levels(99).spellbook(Optional.of(Spellbook.ANCIENT))
			.quest(Quest.DESERT_TREASURE_I, QuestState.FINISHED).build();
		OwnedItems owned = withRunes(bankBuilder(item("Ancient staff"))).build();
		GearResult allowed = optimise(request(ancient, owned, "abyssal-demon#standard").build());
		assertTrue(allowed.forStyle(CombatStyle.MAGIC).get().getLoadout().getSpell().get().isMultiTarget());
		GearResult noBurst = optimise(request(ancient, owned, "abyssal-demon#standard")
			.options(GearOptions.builder().allowMultiTargetSpells(false).build()).build());
		assertFalse(noBurst.forStyle(CombatStyle.MAGIC).get().getLoadout().getSpell().get().isMultiTarget());
	}

	@Test
	public void poweredStaffNeedsNoRunes()
	{
		GearResult r = optimise(request(MAXED, bank(item("Trident of the Seas", "Charged")), "cow#1").build());
		Loadout magic = r.forStyle(CombatStyle.MAGIC).get().getLoadout();
		assertFalse(magic.getSpell().isPresent());
		assertEquals(item("Trident of the Seas", "Charged"), magic.weapon().get());
	}

	// ---- constraints (task 3)

	@Test
	public void requiredProtectiveItemForcesTheSlot()
	{
		// Unconstrained, the slayer helmet (on task) would win the head slot by far.
		RequiredItems earmuffs = new RequiredItems(ImmutableSet.of(item("Earmuffs").getId()), "protects the ears");
		GearResult free = optimise(request(MAXED, bank(item("Abyssal whip"), item("Earmuffs"),
			item("Slayer helmet (i)")), "banshee").build());
		assertEquals(item("Slayer helmet (i)"), worn(free, CombatStyle.MELEE, EquipmentSlot.HEAD));
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Earmuffs"), item("Slayer helmet (i)")),
			"banshee").constraints(GearConstraints.builder().required(ImmutableList.of(earmuffs)).build()).build());
		for (StyleLoadout s : r.getByStyle().values())
		{
			assertEquals(item("Earmuffs"), s.getLoadout().item(EquipmentSlot.HEAD).orElse(null));
		}
		assertEquals("Required: protects the ears",
			r.forStyle(CombatStyle.MELEE).get().getNotes().get(EquipmentSlot.HEAD));
	}

	@Test
	public void unownedRequiredItemIsReportedAndIgnored()
	{
		RequiredItems earmuffs = new RequiredItems(ImmutableSet.of(item("Earmuffs").getId()), "protects the ears");
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip")), "banshee")
			.constraints(GearConstraints.builder().required(ImmutableList.of(earmuffs)).build()).build());
		assertEquals(ImmutableList.of(earmuffs), r.getUnmetRequirements());
		assertTrue(r.forStyle(CombatStyle.MELEE).isPresent());
	}

	@Test
	public void weaponsThatCannotDamageAreNotPicked()
	{
		// Kurask: only leaf-bladed weapons, broad ammunition and Magic Dart (wiki Kurask).
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Leaf-bladed sword"),
			item("Magic shortbow"), item("Rune arrow", "Unpoisoned")), "kurask#normal").build());
		assertEquals(item("Leaf-bladed sword"), worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
		assertFalse(r.forStyle(CombatStyle.RANGED).isPresent());

		r = optimise(request(MAXED, bank(item("Magic shortbow"), item("Rune arrow", "Unpoisoned"),
			item("Broad arrows")), "kurask#normal").build());
		assertEquals(item("Broad arrows"), worn(r, CombatStyle.RANGED, EquipmentSlot.AMMO));
	}

	@Test
	public void forbiddenItemsAndCategoriesAreNotUsed()
	{
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Dragon scimitar")), "cow#1")
			.constraints(GearConstraints.builder().forbiddenItemIds(ImmutableSet.of(item("Abyssal whip").getId()))
				.build()).build());
		assertEquals(item("Dragon scimitar"), worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
		assertTrue(excluded(r, item("Abyssal whip").getId(), ExcludedItem.Reason.FORBIDDEN));

		r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Dragon scimitar")), "cow#1")
			.constraints(GearConstraints.builder().forbiddenWeaponCategories(ImmutableSet.of("WHIP")).build()).build());
		assertEquals(item("Dragon scimitar"), worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
	}

	@Test
	public void lockedSlotKeepsItsItem()
	{
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Earmuffs"), item("Berserker helm")),
			"cow#1").constraints(GearConstraints.builder()
			.lockedSlots(ImmutableMap.of(EquipmentSlot.HEAD, item("Earmuffs").getId())).build()).build());
		assertEquals(item("Earmuffs"), worn(r, CombatStyle.MELEE, EquipmentSlot.HEAD));
	}

	@Test
	public void lockingAnUnownedItemLeavesNoLoadout()
	{
		GearResult r = optimizer.optimise(request(MAXED, bank(item("Abyssal whip")), "cow#1")
			.constraints(GearConstraints.builder()
				.lockedSlots(ImmutableMap.of(EquipmentSlot.HEAD, item("Earmuffs").getId())).build()).build());
		assertTrue(r.getByStyle().isEmpty());
	}

	// ---- candidate filtering (task 2)

	@Test
	public void unknownRequirementsAreExcludedAndReported()
	{
		EquipmentItem lantern = data().items().stream().filter(i -> !i.getRequirements().isKnown()).findFirst().get();
		GearResult r = optimise(request(MAXED, bank(lantern, item("Abyssal whip")), "cow#1").build());
		assertTrue(excluded(r, lantern.getId(), ExcludedItem.Reason.UNKNOWN_REQUIREMENTS));
		for (StyleLoadout s : r.getByStyle().values())
		{
			assertFalse(s.getLoadout().getItems().containsValue(lantern));
		}
	}

	@Test
	public void unmetRequirementsAreExcluded()
	{
		PlayerProfile weak = GearTestSupport.levels(40).build();
		GearResult r = optimise(request(weak, bank(item("Abyssal whip"), item("Dragon scimitar")), "cow#1").build());
		assertTrue(excluded(r, item("Abyssal whip").getId(), ExcludedItem.Reason.REQUIREMENTS_NOT_MET));
		assertEquals(null, worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
	}

	@Test
	public void uncheckedVersionsAreNotOffered()
	{
		GearResult r = optimise(request(MAXED, bank(item("Trident of the Seas", "Uncharged")), "cow#1").build());
		assertFalse(r.forStyle(CombatStyle.MAGIC).isPresent());
		assertTrue(excluded(r, item("Trident of the Seas", "Uncharged").getId(),
			ExcludedItem.Reason.NEEDS_CHARGES_OR_REPAIR));
	}

	@Test
	public void chargedVersionsMappedToAnUnchargedRecordAreOffered()
	{
		// A charged amulet of glory has the uncharged record's stats and is owned as it (stat canonicalisation).
		EquipmentItem glory = item("Amulet of glory", "Uncharged");
		assertEquals(glory.getId(), item("Amulet of glory", "4").getCanonicalId());
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), glory), "cow#1").build());
		assertEquals(glory, worn(r, CombatStyle.MELEE, EquipmentSlot.NECK));
	}

	@Test
	public void configExclusionsAreRespected()
	{
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Dragon scimitar")), "cow#1")
			.options(GearOptions.builder().excludedItemIds(ImmutableSet.of(item("Abyssal whip").getId())).build())
			.build());
		assertEquals(item("Dragon scimitar"), worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
		assertTrue(excluded(r, item("Abyssal whip").getId(), ExcludedItem.Reason.EXCLUDED_BY_CONFIG));
	}

	@Test
	public void storagesOptionLimitsWhatCountsAsOwned()
	{
		OwnedItems owned = OwnedItems.builder().add(ItemStorage.BANK, item("Abyssal whip").getId(), 1)
			.add(ItemStorage.INVENTORY, item("Dragon scimitar").getId(), 1).build();
		GearResult r = optimise(request(MAXED, owned, "cow#1")
			.options(GearOptions.builder().storages(ImmutableSet.of(ItemStorage.INVENTORY)).build()).build());
		assertEquals(item("Dragon scimitar"), worn(r, CombatStyle.MELEE, EquipmentSlot.WEAPON));
	}

	// ---- tie-break (task 6)

	@Test
	public void equalDpsPrefersWornThenDefenceAgainstTheMonster()
	{
		// Rune platebody and chainbody add nothing to melee DPS; cows hit with crush, and the chainbody has more
		// crush defence.
		GearResult r = optimise(request(MAXED, bank(item("Abyssal whip"), item("Rune platebody"),
			item("Rune chainbody")), "cow#1").build());
		assertEquals(item("Rune chainbody"), worn(r, CombatStyle.MELEE, EquipmentSlot.BODY));

		OwnedItems wearingPlate = bankBuilder(item("Abyssal whip"), item("Rune chainbody"))
			.add(ItemStorage.WORN, item("Rune platebody").getId(), 1).build();
		r = optimise(request(MAXED, wearingPlate, "cow#1").build());
		assertEquals(item("Rune platebody"), worn(r, CombatStyle.MELEE, EquipmentSlot.BODY));
	}

	@Test
	public void equalDpsKeepsTheWornItemOverAStatGainThatChangesNothing()
	{
		// With an amulet of fury, spiked boots' +2 strength does not change the whip's best DPS (checked below), so the
		// worn leather boots stay although the spiked boots are better on paper.
		OwnedItems owned = bankBuilder(item("Abyssal whip"), item("Amulet of fury"), item("Spiked boots"))
			.add(ItemStorage.WORN, item("Leather boots").getId(), 1).build();
		GearResult r = optimise(request(MAXED, owned, "cow#1").onTask(false).build());
		assertEquals(item("Leather boots"), worn(r, CombatStyle.MELEE, EquipmentSlot.FEET));
		Loadout chosen = r.forStyle(CombatStyle.MELEE).get().getLoadout();
		Map<EquipmentSlot, EquipmentItem> spiked = new java.util.EnumMap<>(chosen.getItems());
		spiked.put(EquipmentSlot.FEET, item("Spiked boots"));
		double withSpiked = new com.slayercompanion.combat.DpsCalculator(data().spells(),
			new com.slayercompanion.combat.effects.EffectModifierSource()).calculate(
			Loadout.of(spiked, chosen.getStyle(), chosen.getSpell()), MAXED, GearTestSupport.monster("cow#1"),
			com.slayercompanion.combat.CombatAssumptions.NONE.withOnSlayerTask(false)).getDps();
		assertEquals(r.forStyle(CombatStyle.MELEE).get().getDps().getDps(), withSpiked, 1e-12);
	}

	// ---- result shape

	@Test
	public void bestIsTheHighestStyleAndNotesExplainEverySlot()
	{
		GearResult r = optimise(request(MAXED, withRunes(bankBuilder(item("Abyssal whip"), item("Magic shortbow"),
			item("Rune arrow", "Unpoisoned"), item("Mystic fire staff"), item("Berserker helm"))).build(),
			"abyssal-demon#standard").build());
		double max = r.getByStyle().values().stream().mapToDouble(s -> s.getDps().getDps()).max().getAsDouble();
		assertEquals(max, r.getBest().get().getDps().getDps(), 0);
		for (StyleLoadout s : r.getByStyle().values())
		{
			assertEquals(s.getLoadout().getItems().keySet(), s.getNotes().keySet());
			s.getNotes().values().forEach(n -> assertFalse(n.isEmpty()));
		}
	}

	@Test
	public void nothingOwnedStillPunches()
	{
		GearResult r = optimise(request(MAXED, OwnedItems.empty(), "cow#1").build());
		assertEquals(Collections.emptyMap(), r.forStyle(CombatStyle.MELEE).get().getLoadout().getItems());
		assertFalse(r.forStyle(CombatStyle.RANGED).isPresent());
	}

	@Test
	public void cancellationStopsTheSearch()
	{
		try
		{
			optimizer.optimise(request(MAXED, bank(item("Abyssal whip")), "cow#1").build(), () -> true);
			fail("expected cancellation");
		}
		catch (CancellationException expected)
		{
			// The search polls the flag before each weapon.
		}
	}

	@Test
	public void requirementEvaluatorHandlesEveryType()
	{
		assertEquals(RequirementStatus.MET, RequirementEvaluator.all(
			item("Abyssal whip").getRequirements().get(), RequirementContext.of(MAXED, OwnedItems.empty())).getStatus());
		assertEquals(RequirementStatus.UNMET, RequirementEvaluator.all(
			item("Abyssal whip").getRequirements().get(), RequirementContext.of(GearTestSupport.levels(1).build(), OwnedItems.empty())).getStatus());
		// Dragon scimitar needs Monkey Madness I.
		assertEquals(RequirementStatus.UNMET, RequirementEvaluator.all(
			item("Dragon scimitar").getRequirements().get(), RequirementContext.of(GearTestSupport.levels(99).build(), OwnedItems.empty())).getStatus());
		assertEquals(RequirementStatus.MET, RequirementEvaluator.all(
			item("Dragon scimitar").getRequirements().get(), RequirementContext.of(MAXED, OwnedItems.empty())).getStatus());
		assertEquals(99, MAXED.level(Skill.ATTACK));
	}

	private static List<String> modifiers(GearResult r, CombatStyle style)
	{
		return r.forStyle(style).get().getDps().getBreakdown().getModifiers();
	}

	private static boolean excluded(GearResult r, int id, ExcludedItem.Reason reason)
	{
		return r.getExcluded().stream().anyMatch(e -> e.getItemId() == id && e.getReason() == reason);
	}
}
