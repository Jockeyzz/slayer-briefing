package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.Set;

/**
 * Obsidian armour set and berserker necklace with an obsidian melee weapon
 * (https://oldschool.runescape.wiki/w/Obsidian_armour, https://oldschool.runescape.wiki/w/Berserker_necklace): the set
 * (helm, platebody, platelegs) gives +10% accuracy and damage, the necklace +20% damage.
 *
 * <p>Stage: attack roll and max hit, after the slayer helmet / salve. Stacking (dps-formulas.md A6): the set's and the
 * necklace's damage add up to one x1.3 multiplier, as https://oldschool.runescape.wiki/w/Maximum_melee_hit lists them.
 */
final class ObsidianEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "obsidian";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.OBSIDIAN_HELM, Effect.OBSIDIAN_BODY, Effect.OBSIDIAN_LEGS, Effect.OBSIDIAN_WEAPON,
			Effect.BERSERKER_NECKLACE);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.MELEE && Gear.wields(c, Effect.OBSIDIAN_WEAPON)
			&& (set(c) || Gear.wears(c, Effect.BERSERKER_NECKLACE));
	}

	private static boolean set(CombatContext c)
	{
		return Gear.wears(c, Effect.OBSIDIAN_HELM) && Gear.wears(c, Effect.OBSIDIAN_BODY)
			&& Gear.wears(c, Effect.OBSIDIAN_LEGS);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		return set(c) ? Gear.scale(roll, 11, 10) : roll;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		int percent = (set(c) ? 10 : 0) + (Gear.wears(c, Effect.BERSERKER_NECKLACE) ? 20 : 0);
		return Gear.scale(maxHit, 100 + percent, 100);
	}
}
