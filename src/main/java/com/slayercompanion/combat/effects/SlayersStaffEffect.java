package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.Effect;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * Slayer's staff (e) casting Magic Dart on a slayer task: base max hit floor(Magic / 6) + 13 instead of
 * floor(Magic / 10) + 10 (https://oldschool.runescape.wiki/w/Magic_Dart, https://oldschool.runescape.wiki/w/Slayer's_staff_(e)).
 *
 * <p>Stage: magic base max hit (replaces it), before flat additions and the damage pool.
 */
final class SlayersStaffEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "slayer's staff (e)";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.SLAYERS_STAFF_E);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getAssumptions().isOnSlayerTask() && Gear.wields(c, Effect.SLAYERS_STAFF_E)
			&& c.getLoadout().getSpell().map(DamageRules::isMagicDart).orElse(false);
	}

	@Override
	public int magicBaseMaxHit(CombatContext c, int baseMaxHit)
	{
		return c.visibleLevel(Skill.MAGIC) / 6 + 13;
	}
}
