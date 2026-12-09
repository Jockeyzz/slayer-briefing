package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.MonsterAttribute;
import java.util.Set;

/**
 * Demonbane spells (Inferior, Superior, Dark Demonbane) against demons: +20% accuracy, scaled by the target's
 * {@link DemonbaneVulnerability} (https://oldschool.runescape.wiki/w/Demonbane_spells). The Mark of Darkness bonuses
 * (and the purging staff's doubling of them) are not modelled: the plugin assumes Mark of Darkness is not active.
 *
 * <p>Stage: attack roll.
 */
final class DemonbaneSpellEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "demonbane spell";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of();
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return Gear.target(c, MonsterAttribute.DEMON)
			&& c.getLoadout().getSpell().map(DamageRules::isDemonbaneSpell).orElse(false);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.scale(roll, 1000 + DemonbaneVulnerability.scaledPermille(20, c.getMonster()), 1000);
	}
}
