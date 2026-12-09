package com.slayercompanion.combat;

import com.slayercompanion.data.Effect;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.Spellbook;
import java.util.Collection;
import java.util.Locale;
import java.util.OptionalInt;

/**
 * Base max hits of spells and powered staves' built-in spells, before any damage bonus
 * (https://oldschool.runescape.wiki/w/Maximum_magic_hit step 1). {@code magicLevel} is the visible (boosted)
 * Magic level.
 */
final class MagicBaseMaxHit
{
	private MagicBaseMaxHit()
	{
	}

	/**
	 * Base max hit of a cast spell. Empty when the spell's formula is not modelled.
	 *
	 * <p>Standard-book air, water and earth spells: "The maximum hit for air, water, and earth spells increases to
	 * match the maximum hit of the highest unlocked elemental spell for that tier" (footnote on the wiki page's
	 * base damage table). A spell counts as unlocked when the visible Magic level meets its requirement, since a
	 * boosted level lets the player cast it (https://oldschool.runescape.wiki/w/Magic_potion).
	 */
	static OptionalInt ofSpell(Spell spell, int magicLevel, Collection<Spell> allSpells)
	{
		if (spell.getMaxHitFormula().isPresent())
		{
			if ("MAGIC_DART".equals(spell.getMaxHitFormula().get()))
			{
				// https://oldschool.runescape.wiki/w/Magic_Dart: floor(Magic / 10) + 10.
				return OptionalInt.of(magicLevel / 10 + 10);
			}
			return OptionalInt.empty();
		}
		if (!spell.getBaseMaxHit().isPresent())
		{
			return OptionalInt.empty();
		}
		int base = spell.getBaseMaxHit().getAsInt();
		String tier = elementalTier(spell);
		if (tier == null)
		{
			return OptionalInt.of(base);
		}
		for (Spell other : allSpells)
		{
			if (tier.equals(elementalTier(other)) && other.getMagicLevel() <= magicLevel
				&& other.getBaseMaxHit().isPresent())
			{
				base = Math.max(base, other.getBaseMaxHit().getAsInt());
			}
		}
		return OptionalInt.of(base);
	}

	/** "strike", "bolt", ... for standard-book elemental spells; null otherwise. */
	private static String elementalTier(Spell spell)
	{
		if (spell.getSpellbook() != Spellbook.STANDARD || !spell.getElement().isPresent())
		{
			return null;
		}
		String name = spell.getName();
		return name.substring(name.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT);
	}

	/**
	 * Built-in spell of a powered staff, from its effect tag. Formulas: https://oldschool.runescape.wiki/w/Maximum_magic_hit
	 * (powered staves table). Empty when the staff's spell is not modelled.
	 */
	static OptionalInt ofPoweredStaff(EquipmentItem weapon, int magicLevel)
	{
		for (Effect effect : weapon.getEffects())
		{
			switch (effect)
			{
				case POWERED_TRIDENT_OF_THE_SEAS:
					return OptionalInt.of(magicLevel / 3 - 5);
				case POWERED_TRIDENT_OF_THE_SWAMP:
					return OptionalInt.of(magicLevel / 3 - 2);
				case POWERED_SANGUINESTI:
					return OptionalInt.of(magicLevel / 3);
				case POWERED_TUMEKENS_SHADOW:
					return OptionalInt.of(magicLevel / 3 + 1);
				case POWERED_WARPED_SCEPTRE:
					return OptionalInt.of((8 * magicLevel + 96) / 37);
				case POWERED_ACCURSED_SCEPTRE:
				case POWERED_EYE_OF_AYAK:
					return OptionalInt.of(magicLevel / 3 - 6);
				case POWERED_THAMMARONS_SCEPTRE:
					return OptionalInt.of(magicLevel / 3 - 8);
				default:
					break;
			}
		}
		return OptionalInt.empty();
	}
}
