package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Charged revenant weapons in the Wilderness: +50% accuracy and damage against any NPC there
 * (https://oldschool.runescape.wiki/w/Viggora's_chainmace, https://oldschool.runescape.wiki/w/Craw's_bow,
 * https://oldschool.runescape.wiki/w/Accursed_sceptre). Only when the assumptions say the fight is in the Wilderness.
 *
 * <p>Stage: attack roll; damage x1.5 after the slayer helmet / salve for melee, in the additive ranged pool for bows
 * (https://oldschool.runescape.wiki/w/Maximum_ranged_hit: additive with the imbued slayer helmet), and at the
 * {@code sceptreWildy} step after the slayer multiplier for sceptres (https://oldschool.runescape.wiki/w/Maximum_magic_hit).
 */
final class WildernessWeaponEffect implements RangedDamageContributor
{
	@Override
	public String name()
	{
		return "wilderness weapon";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.WILDERNESS_MELEE, Effect.WILDERNESS_RANGED, Effect.WILDERNESS_MAGIC);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		if (!c.getAssumptions().isInWilderness())
		{
			return false;
		}
		switch (c.getCombatStyle())
		{
			case MELEE:
				return Gear.wields(c, Effect.WILDERNESS_MELEE);
			case RANGED:
				return Gear.wields(c, Effect.WILDERNESS_RANGED);
			default:
				return Gear.wields(c, Effect.WILDERNESS_MAGIC);
		}
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.scale(roll, 3, 2);
	}

	@Override
	public int rangedDamagePercent(CombatContext c)
	{
		return 50;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return c.getCombatStyle() == CombatStyle.RANGED ? maxHit : Gear.scale(maxHit, 3, 2);
	}
}
