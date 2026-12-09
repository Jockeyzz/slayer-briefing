package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.WeightedHit;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.MonsterAttribute;
import java.util.List;
import java.util.Set;

/**
 * Keris against kalphites and scabarites (https://oldschool.runescape.wiki/w/Keris): +33% damage, and a 1/51 chance
 * that a hit deals triple damage. Mod Ash (quoted on the page): the effect "works by multiplying the rolled damage by 3".
 *
 * <p>Stage: max hit x1.33 after the slayer helmet / salve; the triple is a post-roll outcome on 1/51 of successful
 * hits.
 */
final class KerisEffect implements ConditionalModifier
{
	private static final int CHANCE = 51;

	@Override
	public String name()
	{
		return "keris";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.KERIS);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.MELEE && Gear.target(c, MonsterAttribute.KALPHITE)
			&& Gear.wields(c, Effect.KERIS);
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return Gear.scale(maxHit, 133, 100);
	}

	@Override
	public void postRoll(CombatContext c, WeightedHit hit, List<WeightedHit> out)
	{
		out.add(new WeightedHit(hit.getProbability() * (CHANCE - 1) / CHANCE, hit.getDamage()));
		out.add(new WeightedHit(hit.getProbability() / CHANCE, hit.getDamage() * 3));
	}
}
