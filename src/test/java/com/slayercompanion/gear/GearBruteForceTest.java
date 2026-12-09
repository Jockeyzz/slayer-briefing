package com.slayercompanion.gear;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.junit.Test;

/**
 * The optimiser's best DPS per style equals an exhaustive search on seeded random small inventories that mix plain
 * items, set pieces, slot-competing effects (slayer helmet vs salve), ammunition of several tiers, two-handed weapons,
 * powered staves and spells with rune-providing staves and tomes.
 */
public class GearBruteForceTest
{
	private static final String[][] POOL = {
		// name, version
		{"Slayer helmet (i)", ""}, {"Void melee helm", "Normal"}, {"Void ranger helm", "Normal"},
		{"Void mage helm", "Normal"}, {"Berserker helm", ""}, {"Black mask", "Uncharged"}, {"Spiny helmet", ""},
		{"Fire cape", "Normal"}, {"Ava's accumulator", ""},
		{"Salve amulet(ei)", ""}, {"Amulet of fury", ""}, {"Occult necklace", ""}, {"Amulet of strength", ""},
		{"Rune arrow", "Unpoisoned"}, {"Amethyst arrow", "Unpoisoned"}, {"Dragon arrow", "Unpoisoned"},
		{"Broad arrows", ""}, {"Runite bolts", "Unpoisoned"}, {"Broad bolts", ""},
		{"Void knight top", "Normal"}, {"Fighter torso", "Normal"}, {"Black d'hide body", ""}, {"Mystic robe top", ""},
		{"Dragon defender", "Normal"}, {"Tome of Fire", "Charged"}, {"Rune kiteshield", ""},
		{"Void knight robe", "Normal"}, {"Bandos tassets", ""},
		{"Void knight gloves", "Normal"}, {"Barrows gloves", ""},
		{"Dragon boots", ""},
		{"Berserker ring (i)", ""}, {"Archers ring (i)", ""},
	};
	private static final String[][] WEAPONS = {
		{"Abyssal whip", ""}, {"Dragon scimitar", ""}, {"Leaf-bladed battleaxe", ""}, {"Dragon 2h sword", ""},
		{"Dragon hunter lance", ""}, {"Arclight", "Charged"}, {"Magic shortbow", ""}, {"Rune crossbow", ""},
		{"Twisted bow", ""}, {"Trident of the Seas", "Charged"}, {"Staff of fire", ""}, {"Mystic fire staff", ""},
		{"Kodai wand", ""}, {"Ancient staff", ""}, {"Slayer's staff (e)", ""}, {"Leaf-bladed sword", ""},
	};
	private static final ImmutableList<String> MONSTERS = ImmutableList.of("abyssal-demon#standard", "kurask#normal",
		"black-dragon#level-227", "ankou#level-75", "fire-giant#level-86", "greater-demon#level-92",
		"aberrant-spectre", "cow#1");

	@Test
	public void optimiserMatchesExhaustiveSearch()
	{
		Random random = new Random(20261208);
		int compared = 0;
		for (int round = 0; round < 100; round++)
		{
			Map<EquipmentSlot, List<EquipmentItem>> bySlot = new EnumMap<>(EquipmentSlot.class);
			for (String[] p : POOL)
			{
				EquipmentItem item = GearTestSupport.item(p[0], p[1]);
				bySlot.computeIfAbsent(item.getSlot(), s -> new ArrayList<>()).add(item);
			}
			List<EquipmentSlot> slots = new ArrayList<>(bySlot.keySet());
			Collections.shuffle(slots, random);
			OwnedItems.Builder owned = OwnedItems.builder().seen(ItemStorage.BANK);
			for (EquipmentSlot slot : slots.subList(0, 6))
			{
				List<EquipmentItem> items = new ArrayList<>(bySlot.get(slot));
				Collections.shuffle(items, random);
				for (EquipmentItem item : items.subList(0, Math.min(items.size(), 1 + random.nextInt(2))))
				{
					owned.add(ItemStorage.BANK, item.getId(), CandidatePool.isProjectile(item) ? 1000 : 1);
				}
			}
			List<String[]> weapons = new ArrayList<>(ImmutableList.copyOf(WEAPONS));
			Collections.shuffle(weapons, random);
			for (String[] w : weapons.subList(0, 3))
			{
				owned.add(ItemStorage.BANK, GearTestSupport.item(w[0], w[1]).getId(), 1);
			}
			if (random.nextBoolean())
			{
				GearTestSupport.withRunes(owned);
			}
			PlayerProfile profile = GearTestSupport.levels(60 + random.nextInt(40))
				.spellbook(Optional.of(random.nextInt(4) == 0 ? Spellbook.ANCIENT : Spellbook.STANDARD))
				.quest(net.runelite.api.Quest.MONKEY_MADNESS_I, net.runelite.api.QuestState.FINISHED).build();
			String monster = MONSTERS.get(random.nextInt(MONSTERS.size()));
			GearRequest request = GearTestSupport.request(profile, owned.build(), monster)
				.onTask(random.nextBoolean()).build();

			GearResult result = new GearOptimizer(GearTestSupport.data()).optimise(request);
			Map<CombatStyle, Double> expected = new BruteForce(GearTestSupport.data(), request,
				Collections.emptyList()).best();
			String where = "round " + round + " vs " + monster + " owning " + request.getOwned().itemIds();
			assertEquals(where, expected.keySet(), result.getByStyle().keySet());
			for (Map.Entry<CombatStyle, Double> e : expected.entrySet())
			{
				assertEquals(where + " " + e.getKey(), e.getValue(), result.getByStyle().get(e.getKey()).getDps()
					.getDps(), 1e-9);
				compared++;
			}
		}
		assertTrue("compared too few styles: " + compared, compared >= 130);
	}
}
