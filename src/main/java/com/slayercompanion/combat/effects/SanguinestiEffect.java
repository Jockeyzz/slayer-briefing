package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.WeightedHit;
import com.slayercompanion.data.Effect;
import java.util.List;
import java.util.Set;

/**
 * Sanguinesti staff life leech (https://oldschool.runescape.wiki/w/Sanguinesti_staff): successful hits with the
 * built-in spell have a 1/5 chance of dealing 8 additional damage (and healing, which DPS ignores).
 *
 * <p>Stage: post-roll outcome on 1/5 of successful hits.
 */
final class SanguinestiEffect implements ConditionalModifier
{
	private static final int CHANCE = 5;
	private static final int EXTRA = 8;

	@Override
	public String name()
	{
		return "life leech";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.POWERED_SANGUINESTI);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return !c.getLoadout().getSpell().isPresent() && Gear.wields(c, Effect.POWERED_SANGUINESTI);
	}

	@Override
	public void postRoll(CombatContext c, WeightedHit hit, List<WeightedHit> out)
	{
		out.add(new WeightedHit(hit.getProbability() * (CHANCE - 1) / CHANCE, hit.getDamage()));
		out.add(new WeightedHit(hit.getProbability() / CHANCE, hit.getDamage() + EXTRA));
	}
}
