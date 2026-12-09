package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Smoke battlestaff / mystic smoke staff with standard-spellbook spells: +10% magic accuracy and +10% to the additive
 * magic damage pool ({@code uniqueStaffBonus}) (https://oldschool.runescape.wiki/w/Smoke_battlestaff,
 * https://oldschool.runescape.wiki/w/Maximum_magic_hit).
 *
 * <p>Stage: attack roll and magic pool.
 */
final class SmokeStaffEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "smoke staff";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.SMOKE_STAFF);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return Gear.wields(c, Effect.SMOKE_STAFF) && Gear.standardSpell(c).isPresent();
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return Gear.scale(roll, 11, 10);
	}

	@Override
	public int magicDamagePermille(CombatContext c)
	{
		return 100;
	}
}
