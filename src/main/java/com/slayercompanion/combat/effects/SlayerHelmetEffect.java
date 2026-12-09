package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Black mask / slayer helmet on a slayer task (https://oldschool.runescape.wiki/w/Slayer_helmet,
 * https://oldschool.runescape.wiki/w/Slayer_helmet_(i), https://oldschool.runescape.wiki/w/Black_mask). Melee accuracy
 * and damage x7/6; imbued also ranged accuracy x1.15 with +15% ranged damage, and magic accuracy x1.15 with the
 * separate magic slayer multiplier x1.15 after the magic damage pool (https://oldschool.runescape.wiki/w/Maximum_magic_hit).
 *
 * <p>Stage: attack roll and max hit; imbued ranged damage goes into {@link RangedDamagePoolEffect} because it adds up
 * with the dragon hunter crossbow, scorching bow and Wilderness bows (https://oldschool.runescape.wiki/w/Maximum_ranged_hit).
 * Stacking: not with a salve amulet that boosts the same attack (the salve wins). Off task it does nothing.
 */
final class SlayerHelmetEffect implements RangedDamageContributor
{
	@Override
	public String name()
	{
		return "slayer helmet";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.SLAYER_HELM, Effect.SLAYER_HELM_I);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		if (!c.getAssumptions().isOnSlayerTask() || SalveEffect.boosts(c))
		{
			return false;
		}
		return Gear.wears(c, Effect.SLAYER_HELM_I)
			|| c.getCombatStyle() == CombatStyle.MELEE && Gear.wears(c, Effect.SLAYER_HELM);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return c.getCombatStyle() == CombatStyle.MELEE ? Gear.scale(roll, 7, 6) : Gear.scale(roll, 23, 20);
	}

	@Override
	public int rangedDamagePercent(CombatContext c)
	{
		return 15;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		switch (c.getCombatStyle())
		{
			case MELEE:
				return Gear.scale(maxHit, 7, 6);
			case MAGIC:
				return Gear.scale(maxHit, 23, 20);
			default:
				return maxHit;
		}
	}
}
