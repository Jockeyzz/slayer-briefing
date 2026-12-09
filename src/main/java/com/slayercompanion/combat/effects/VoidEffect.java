package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Void Knight equipment set effects (https://oldschool.runescape.wiki/w/Void_Knight_equipment,
 * https://oldschool.runescape.wiki/w/Elite_Void_Knight_equipment). The set is a void helm of the style plus top, robe
 * and gloves (normal or elite top/robe).
 *
 * <p>Stage: effective levels. Melee multiplies effective Attack and Strength by 1.1; ranged multiplies effective
 * Ranged attack by 1.1 and effective Ranged strength by 1.1 (1.125 with elite top and robe); magic multiplies the
 * prayer-boosted Magic level by 1.45 before the +9 (https://oldschool.runescape.wiki/w/Damage_per_second/Magic step 2)
 * and elite adds 5% to the additive magic damage pool (https://oldschool.runescape.wiki/w/Maximum_magic_hit).
 * Stacking: multiplies with everything else; it is the first gear effect applied.
 */
final class VoidEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "void";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.VOID_MELEE_HELM, Effect.VOID_RANGED_HELM, Effect.VOID_MAGE_HELM, Effect.VOID_TOP,
			Effect.VOID_ROBE, Effect.VOID_GLOVES, Effect.ELITE_VOID_TOP, Effect.ELITE_VOID_ROBE);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		Effect helm = c.getCombatStyle() == CombatStyle.MELEE ? Effect.VOID_MELEE_HELM
			: c.getCombatStyle() == CombatStyle.RANGED ? Effect.VOID_RANGED_HELM : Effect.VOID_MAGE_HELM;
		return Gear.wears(c, helm) && Gear.wears(c, Effect.VOID_GLOVES)
			&& (Gear.wears(c, Effect.VOID_TOP) || Gear.wears(c, Effect.ELITE_VOID_TOP))
			&& (Gear.wears(c, Effect.VOID_ROBE) || Gear.wears(c, Effect.ELITE_VOID_ROBE));
	}

	private static boolean elite(CombatContext c)
	{
		return Gear.wears(c, Effect.ELITE_VOID_TOP) && Gear.wears(c, Effect.ELITE_VOID_ROBE);
	}

	@Override
	public int effectiveAttackLevel(CombatContext c, int level)
	{
		return c.getCombatStyle() == CombatStyle.MAGIC ? Gear.scale(level, 145, 100) : Gear.scale(level, 11, 10);
	}

	@Override
	public int effectiveStrengthLevel(CombatContext c, int level)
	{
		if (c.getCombatStyle() == CombatStyle.RANGED && elite(c))
		{
			return Gear.scale(level, 1125, 1000);
		}
		return Gear.scale(level, 11, 10);
	}

	@Override
	public int magicDamagePermille(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.MAGIC && elite(c) ? 50 : 0;
	}
}
