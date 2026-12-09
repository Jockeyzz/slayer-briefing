package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.List;
import java.util.Set;

/**
 * Ranged damage bonuses that add up rather than multiply: the imbued slayer helmet's +15% with the dragon hunter
 * crossbow (+25%), scorching bow (+30%) and Craw's/Webweaver bow in the Wilderness (+50%)
 * (https://oldschool.runescape.wiki/w/Maximum_ranged_hit, https://oldschool.runescape.wiki/w/Dragon_hunter_crossbow,
 * https://oldschool.runescape.wiki/w/Scorching_bow). One max hit multiplier of 1 + their sum.
 *
 * <p>Stage: max hit, after crystal armour and the salve amulet, which multiply with it (checked against the
 * osrs-dps-calc reference calculator used in tests: salve (ei) with the dragon hunter crossbow against Vorkath, imbued
 * slayer helmet with crystal armour).
 */
final class RangedDamagePoolEffect implements ConditionalModifier
{
	private final List<RangedDamageContributor> contributors;

	RangedDamagePoolEffect(RangedDamageContributor... contributors)
	{
		this.contributors = ImmutableList.copyOf(contributors);
	}

	@Override
	public String name()
	{
		return "ranged damage";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of();
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.RANGED && percent(c) > 0;
	}

	private int percent(CombatContext c)
	{
		int percent = 0;
		for (RangedDamageContributor contributor : contributors)
		{
			if (contributor.appliesTo(c))
			{
				percent += contributor.rangedDamagePercent(c);
			}
		}
		return percent;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return Gear.scale(maxHit, 100 + percent(c), 100);
	}
}
