package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.Monster;
import java.util.Optional;
import java.util.Set;

/**
 * Elemental weakness (https://oldschool.runescape.wiki/w/Elemental_weakness): a standard-spellbook strike, bolt,
 * blast, wave or surge spell of the target's weak element gains 1% magic accuracy and 1% magic damage per percentage
 * point of weakness. Not other spellbooks, not god spells, not powered staves.
 *
 * <p>Stage: attack roll bonus floor(unmodified roll x w/100), added after every accuracy multiplier. It adds to,
 * rather than multiplies, the slayer helmet, salve, dragon hunter wand and tome of water bonuses, the same shape as
 * the damage (dps-formulas.md A8, matched to the osrs-dps-calc reference calculator used in tests). Max hit +
 * floor(base x w/100), "added after all previous magic damage sources" (slayer helmet (i), salve (i)) and before the
 * tome (https://oldschool.runescape.wiki/w/Maximum_magic_hit).
 */
final class ElementalWeaknessEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "elemental weakness";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of();
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		Optional<Monster.Weakness> weakness = c.getMonster().getWeakness();
		return weakness.isPresent() && Gear.standardSpell(c)
			.flatMap(s -> s.getElement()).map(e -> e == weakness.get().getElement()).orElse(false);
	}

	private static int percent(CombatContext c)
	{
		return c.getMonster().getWeakness().map(Monster.Weakness::getPercent).orElse(0);
	}

	@Override
	public int attackRollBonus(CombatContext c, int base)
	{
		return Gear.scale(base, percent(c), 100);
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		return maxHit + Gear.scale(base, percent(c), 100);
	}
}
