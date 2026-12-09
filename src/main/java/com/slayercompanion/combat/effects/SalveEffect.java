package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.MonsterAttribute;
import java.util.Set;

/**
 * Salve amulet family against undead (https://oldschool.runescape.wiki/w/Salve_amulet,
 * https://oldschool.runescape.wiki/w/Salve_amulet_(ei), https://oldschool.runescape.wiki/w/Undead_(attribute)).
 * Salve: melee x7/6. (e): melee x1.2. (i): melee and ranged x7/6, magic accuracy x1.15 and +15% to the additive magic
 * damage pool. (ei): melee and ranged x1.2, magic accuracy x1.2 and +20% to the pool.
 *
 * <p>Stage: attack roll and max hit (melee/ranged), attack roll and magic pool (magic). Stacking: does not stack with
 * the slayer helmet; where the salve applies to the style it wins ({@link SlayerHelmetEffect} checks
 * {@link #boosts}). Multiplies with void and later effects.
 */
final class SalveEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "salve";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.SALVE, Effect.SALVE_E, Effect.SALVE_I, Effect.SALVE_EI);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return boosts(c);
	}

	/** Whether a worn salve amulet boosts this attack. */
	static boolean boosts(CombatContext c)
	{
		if (!Gear.target(c, MonsterAttribute.UNDEAD))
		{
			return false;
		}
		if (Gear.wears(c, Effect.SALVE_EI) || Gear.wears(c, Effect.SALVE_I))
		{
			return true;
		}
		return c.getCombatStyle() == CombatStyle.MELEE && (Gear.wears(c, Effect.SALVE_E) || Gear.wears(c, Effect.SALVE));
	}

	private static boolean enchanted(CombatContext c)
	{
		return Gear.wears(c, Effect.SALVE_EI) || Gear.wears(c, Effect.SALVE_E);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		if (c.getCombatStyle() == CombatStyle.MAGIC)
		{
			return enchanted(c) ? Gear.scale(roll, 6, 5) : Gear.scale(roll, 23, 20);
		}
		return enchanted(c) ? Gear.scale(roll, 6, 5) : Gear.scale(roll, 7, 6);
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		if (c.getCombatStyle() == CombatStyle.MAGIC)
		{
			return maxHit;
		}
		return enchanted(c) ? Gear.scale(maxHit, 6, 5) : Gear.scale(maxHit, 7, 6);
	}

	@Override
	public int magicDamagePermille(CombatContext c)
	{
		if (c.getCombatStyle() != CombatStyle.MAGIC)
		{
			return 0;
		}
		return enchanted(c) ? 200 : 150;
	}
}
