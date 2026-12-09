package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.MonsterAttribute;
import java.util.Set;

/**
 * Dragonbane weapons against draconic monsters (https://oldschool.runescape.wiki/w/Dragonbane_weapons): dragon hunter
 * lance +20% melee accuracy and damage (https://oldschool.runescape.wiki/w/Dragon_hunter_lance); dragon hunter
 * crossbow +30% ranged accuracy and +25% damage added to the imbued slayer helmet's
 * (https://oldschool.runescape.wiki/w/Dragon_hunter_crossbow); dragon hunter wand +75% magic accuracy and x1.4 damage at
 * the dragonbane step after the magic slayer multiplier (https://oldschool.runescape.wiki/w/Dragon_hunter_wand,
 * https://oldschool.runescape.wiki/w/Maximum_magic_hit).
 *
 * <p>Stage: attack roll and max hit after the slayer helmet / salve; crossbow damage in the additive ranged pool.
 */
final class DragonbaneEffect implements RangedDamageContributor
{
	@Override
	public String name()
	{
		return "dragonbane";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.DRAGON_HUNTER_LANCE, Effect.DRAGON_HUNTER_CROSSBOW, Effect.DRAGON_HUNTER_WAND);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		if (!Gear.target(c, MonsterAttribute.DRAGON))
		{
			return false;
		}
		switch (c.getCombatStyle())
		{
			case MELEE:
				return Gear.wields(c, Effect.DRAGON_HUNTER_LANCE);
			case RANGED:
				return Gear.wields(c, Effect.DRAGON_HUNTER_CROSSBOW);
			default:
				return Gear.wields(c, Effect.DRAGON_HUNTER_WAND);
		}
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		switch (c.getCombatStyle())
		{
			case MELEE:
				return Gear.scale(roll, 6, 5);
			case RANGED:
				return Gear.scale(roll, 13, 10);
			default:
				return Gear.scale(roll, 7, 4);
		}
	}

	@Override
	public int rangedDamagePercent(CombatContext c)
	{
		return 25;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		switch (c.getCombatStyle())
		{
			case MELEE:
				return Gear.scale(maxHit, 6, 5);
			case MAGIC:
				return Gear.scale(maxHit, 7, 5);
			default:
				return maxHit;
		}
	}
}
