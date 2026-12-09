package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.Element;
import java.util.Set;

/**
 * Charged tomes with standard-spellbook spells of their element, against NPCs: x1.1 damage
 * (https://oldschool.runescape.wiki/w/Tome_of_fire, https://oldschool.runescape.wiki/w/Tome_of_water,
 * https://oldschool.runescape.wiki/w/Tome_of_earth); the tome of water also +20% accuracy.
 *
 * <p>Stage: attack roll; max hit at the {@code tome} step, after elemental weakness
 * (https://oldschool.runescape.wiki/w/Maximum_magic_hit step 3).
 */
final class TomeEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "tome";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.TOME_OF_FIRE, Effect.TOME_OF_WATER, Effect.TOME_OF_EARTH);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		Element element = Gear.standardSpell(c).flatMap(s -> s.getElement()).orElse(null);
		return element == Element.FIRE && Gear.wears(c, Effect.TOME_OF_FIRE)
			|| element == Element.WATER && Gear.wears(c, Effect.TOME_OF_WATER)
			|| element == Element.EARTH && Gear.wears(c, Effect.TOME_OF_EARTH);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.wears(c, Effect.TOME_OF_WATER) ? Gear.scale(roll, 6, 5) : roll;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return Gear.scale(maxHit, 11, 10);
	}
}
