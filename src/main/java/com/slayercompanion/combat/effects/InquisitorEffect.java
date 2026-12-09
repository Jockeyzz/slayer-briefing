package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Inquisitor's armour with crush attacks (https://oldschool.runescape.wiki/w/Inquisitor's_armour): great helm +0.5%,
 * hauberk +1%, plateskirt +1% to accuracy and damage, added together (full set 1.025,
 * https://oldschool.runescape.wiki/w/Maximum_melee_hit).
 *
 * <p>Stage: attack roll and max hit, after the slayer helmet / salve.
 */
final class InquisitorEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "inquisitor";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.INQUISITOR_HELM, Effect.INQUISITOR_BODY, Effect.INQUISITOR_LEGS);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getAttackType() == AttackType.CRUSH && permille(c) > 0;
	}

	private static int permille(CombatContext c)
	{
		return (Gear.wears(c, Effect.INQUISITOR_HELM) ? 5 : 0) + (Gear.wears(c, Effect.INQUISITOR_BODY) ? 10 : 0)
			+ (Gear.wears(c, Effect.INQUISITOR_LEGS) ? 10 : 0);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.scale(roll, 1000 + permille(c), 1000);
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return Gear.scale(maxHit, 1000 + permille(c), 1000);
	}
}
