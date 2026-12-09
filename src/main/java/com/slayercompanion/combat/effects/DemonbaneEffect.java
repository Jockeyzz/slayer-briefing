package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.MonsterAttribute;
import java.util.Set;

/**
 * Demonbane weapons against demons (https://oldschool.runescape.wiki/w/Demonbane_weapons,
 * https://oldschool.runescape.wiki/w/Demon_(attribute)): Silverlight and Darklight (and uncharged Arclight) +60%,
 * charged Arclight and Emberlight +70% melee accuracy and damage (https://oldschool.runescape.wiki/w/Silverlight,
 * https://oldschool.runescape.wiki/w/Arclight, https://oldschool.runescape.wiki/w/Emberlight); the scorching bow +30%
 * ranged accuracy and damage, its damage added to the imbued slayer helmet's
 * (https://oldschool.runescape.wiki/w/Scorching_bow). Each bonus is scaled by the target's
 * {@link DemonbaneVulnerability}.
 *
 * <p>Stage: attack roll and max hit after the slayer helmet / salve (melee); scorching bow damage in the additive
 * ranged pool. Silverlight/Darklight accuracy (dps-formulas.md A5) matches the osrs-dps-calc reference calculator used
 * in tests.
 */
final class DemonbaneEffect implements RangedDamageContributor
{
	@Override
	public String name()
	{
		return "demonbane";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.SILVERLIGHT, Effect.DARKLIGHT, Effect.ARCLIGHT, Effect.EMBERLIGHT,
			Effect.SCORCHING_BOW);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return Gear.target(c, MonsterAttribute.DEMON) && percent(c) > 0;
	}

	private static int percent(CombatContext c)
	{
		if (c.getCombatStyle() == CombatStyle.RANGED)
		{
			return Gear.wields(c, Effect.SCORCHING_BOW) ? 30 : 0;
		}
		if (c.getCombatStyle() != CombatStyle.MELEE)
		{
			return 0;
		}
		if (Gear.wields(c, Effect.ARCLIGHT) || Gear.wields(c, Effect.EMBERLIGHT))
		{
			return 70;
		}
		return Gear.wields(c, Effect.SILVERLIGHT) || Gear.wields(c, Effect.DARKLIGHT) ? 60 : 0;
	}

	private static int permille(CombatContext c)
	{
		return DemonbaneVulnerability.scaledPermille(percent(c), c.getMonster());
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.scale(roll, 1000 + permille(c), 1000);
	}

	@Override
	public int rangedDamagePercent(CombatContext c)
	{
		return permille(c) / 10;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return c.getCombatStyle() == CombatStyle.MELEE ? Gear.scale(maxHit, 1000 + permille(c), 1000) : maxHit;
	}
}
