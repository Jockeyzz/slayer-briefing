package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.WeightedHit;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.List;
import java.util.Set;

/**
 * Monster damage reductions:
 * <ul>
 * <li>Zogres, skogres and Slash Bash take a quarter of the damage ("Damage divided by 4", Mod Ash, quoted on
 *     https://oldschool.runescape.wiki/w/Zogre and https://oldschool.runescape.wiki/w/Skogre), half with Crumble Undead
 *     (https://oldschool.runescape.wiki/w/Slash_Bash). Brutal arrows deal full damage, but the data has no tag for them
 *     (listed in UNSUPPORTED.md).</li>
 * <li>Kraken and cave kraken: ranged hits are divided by 7, with a floor of 1 (Mod Ash, quoted on
 *     https://oldschool.runescape.wiki/w/Kraken; https://oldschool.runescape.wiki/w/Cave_kraken).</li>
 * </ul>
 *
 * <p>Stage: post-roll, after procs. Accuracy is not affected.
 */
final class DamageReductionEffect implements ConditionalModifier
{
	private static final Set<String> OGRES = ImmutableSet.of("Zogre", "Skogre", "Slash Bash");
	private static final Set<String> KRAKENS = ImmutableSet.of("Kraken", "Cave kraken");

	@Override
	public String name()
	{
		return "damage reduction";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of();
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		String name = c.getMonster().getName();
		return OGRES.contains(name) || KRAKENS.contains(name) && c.getCombatStyle() == CombatStyle.RANGED;
	}

	@Override
	public void postRoll(CombatContext c, WeightedHit hit, List<WeightedHit> out)
	{
		int damage = hit.getDamage();
		if (KRAKENS.contains(c.getMonster().getName()))
		{
			damage = damage == 0 ? 0 : Math.max(1, damage / 7);
		}
		else
		{
			boolean crumble = c.getLoadout().getSpell().map(s -> "Crumble Undead".equals(s.getName())).orElse(false);
			damage = damage / (crumble ? 2 : 4);
		}
		out.add(new WeightedHit(hit.getProbability(), damage));
	}
}
