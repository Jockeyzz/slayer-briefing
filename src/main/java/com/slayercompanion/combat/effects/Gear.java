package com.slayercompanion.combat.effects;

import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.MonsterAttribute;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.Spellbook;
import java.util.Optional;

/**
 * Small helpers shared by the effects: worn tags, the target's attributes and floored scaling.
 */
final class Gear
{
	private Gear()
	{
	}

	static boolean wears(Loadout loadout, Effect effect)
	{
		for (EquipmentItem item : loadout.getItems().values())
		{
			if (item.getEffects().contains(effect))
			{
				return true;
			}
		}
		return false;
	}

	static boolean wears(CombatContext c, Effect effect)
	{
		return wears(c.getLoadout(), effect);
	}

	static boolean wields(Loadout loadout, Effect effect)
	{
		return loadout.weapon().map(w -> w.getEffects().contains(effect)).orElse(false);
	}

	static boolean wields(CombatContext c, Effect effect)
	{
		return wields(c.getLoadout(), effect);
	}

	static boolean target(CombatContext c, MonsterAttribute attribute)
	{
		return c.getMonster().getAttributes().contains(attribute);
	}

	static boolean style(CombatContext c, CombatStyle style)
	{
		return c.getCombatStyle() == style;
	}

	/** The spell cast, if it is from the standard spellbook. */
	static Optional<Spell> standardSpell(CombatContext c)
	{
		return c.getLoadout().getSpell().filter(s -> s.getSpellbook() == Spellbook.STANDARD);
	}

	/** floor(value * numerator / denominator), for non-negative values. */
	static int scale(int value, int numerator, int denominator)
	{
		return (int) ((long) value * numerator / denominator);
	}
}
