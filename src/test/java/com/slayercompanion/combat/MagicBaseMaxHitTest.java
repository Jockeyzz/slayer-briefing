package com.slayercompanion.combat;

import com.slayercompanion.data.Spell;
import java.util.Collection;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import org.junit.Test;

public class MagicBaseMaxHitTest
{
	private static final Collection<Spell> SPELLS = CombatFixtures.data().spells();

	private static int spell(String name, int magicLevel)
	{
		Spell spell = CombatFixtures.data().spell(name).orElseThrow(IllegalStateException::new);
		return MagicBaseMaxHit.ofSpell(spell, magicLevel, SPELLS).getAsInt();
	}

	private static int staff(int itemId, int magicLevel)
	{
		return MagicBaseMaxHit.ofPoweredStaff(CombatFixtures.item(itemId), magicLevel).getAsInt();
	}

	@Test
	public void fixedSpellsUseTheirBase()
	{
		assertEquals(24, spell("Fire Surge", 99));
		assertEquals(30, spell("Ice Barrage", 99));
		assertEquals(25, spell("Iban Blast", 50));
	}

	@Test
	public void lowerElementsMatchTheHighestUnlockedSpellOfTheirTier()
	{
		// Wiki base table footnote: Wind Strike shows 8 because Fire Strike (level 13) is unlocked.
		assertEquals(8, spell("Wind Strike", 13));
		assertEquals(6, spell("Wind Strike", 12));
		assertEquals(2, spell("Wind Strike", 1));
		assertEquals(11, spell("Earth Bolt", 34));
		assertEquals(12, spell("Earth Bolt", 35));
		// Fire spells are already the top of their tier.
		assertEquals(24, spell("Fire Surge", 95));
	}

	@Test
	public void magicDartScalesWithMagic()
	{
		// https://oldschool.runescape.wiki/w/Magic_Dart: floor(75 / 10) + 10.
		assertEquals(17, spell("Magic Dart", 75));
		assertEquals(19, spell("Magic Dart", 99));
	}

	@Test
	public void poweredStaves()
	{
		// Values the wiki's Sanguinesti staff page quotes: tridents of the seas 20 at 75, of the swamp 24 at 78,
		// sanguinesti 27 at 82, Tumeken's shadow 29 at 85.
		assertEquals(20, staff(11905, 75));
		assertEquals(24, staff(12899, 78));
		assertEquals(27, staff(22323, 82));
		assertEquals(29, staff(27275, 85));
		// Maximum magic hit table at 99: warped sceptre floor((8*99+96)/37) = 24, accursed 27, Eye of Ayak 27.
		assertEquals(24, staff(28585, 99));
		assertEquals(27, staff(27665, 99));
		assertEquals(27, staff(31113, 99));
		// An uncharged trident has no built-in spell.
		assertFalse(MagicBaseMaxHit.ofPoweredStaff(CombatFixtures.item(11908), 99).isPresent());
	}
}
