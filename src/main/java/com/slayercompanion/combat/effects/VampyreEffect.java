package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.WeightedHit;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import java.util.List;
import java.util.Set;

/**
 * Anti-vampyre gear against vampyres (https://oldschool.runescape.wiki/w/Silver_weaponry):
 * <ul>
 * <li>Ivandis flail x1.2, blisterwood flail x1.25 damage and +5% accuracy against every tier
 *     (https://oldschool.runescape.wiki/w/Ivandis_flail, https://oldschool.runescape.wiki/w/Blisterwood_flail; both in the
 *     max hit multiplier table of https://oldschool.runescape.wiki/w/Maximum_melee_hit).</li>
 * <li>Silverlight, Darklight and Arclight: +10% damage against tier 1 (https://oldschool.runescape.wiki/w/Arclight).</li>
 * <li>Efaritay's aid: +15% accuracy with silver weapons; +10% damage to weapons that can normally harm the tier; regular
 *     weapons deal half damage to tier 2 (https://oldschool.runescape.wiki/w/Efaritay's_aid). It multiplies with a
 *     silver weapon's own tier-1 bonus (the Silverlight family can "normally harm" tier 1).</li>
 * </ul>
 * Silver weapons known to the data: the flails and the Silverlight family ({@link DamageRules#wieldsSilver}).
 *
 * <p>Stage: attack roll and max hit after the slayer helmet (Efaritay's aid "stackable with" it); the halving is
 * post-roll. Whether the weapon can damage the tier at all is {@link DamageRules}' job. The wiki DPS calculator
 * applies the flail bonuses to each damage roll instead of the max hit (same max hit, slightly lower average); this
 * follows the wiki's max hit table instead.
 */
final class VampyreEffect implements ConditionalModifier
{
	@Override
	public String name()
	{
		return "vampyrebane";
	}

	@Override
	public Set<Effect> tags()
	{
		return ImmutableSet.of(Effect.IVANDIS_FLAIL, Effect.BLISTERWOOD_FLAIL, Effect.EFARITAYS_AID);
	}

	@Override
	public boolean appliesTo(CombatContext c)
	{
		int tier = DamageRules.vampyreTier(c.getMonster());
		return c.getCombatStyle() == CombatStyle.MELEE && tier > 0
			&& (flail(c) || efaritay(c) || tier == 1 && DamageRules.wieldsSilver(c.getLoadout()));
	}

	private static boolean flail(CombatContext c)
	{
		return Gear.wields(c, Effect.IVANDIS_FLAIL) || Gear.wields(c, Effect.BLISTERWOOD_FLAIL);
	}

	private static boolean efaritay(CombatContext c)
	{
		return Gear.wears(c, Effect.EFARITAYS_AID);
	}

	/** Whether the weapon damages this tier without Efaritay's aid. */
	private static boolean harmsTier(CombatContext c)
	{
		int tier = DamageRules.vampyreTier(c.getMonster());
		return tier == 1 || tier == 2 && DamageRules.wieldsSilver(c.getLoadout()) || tier == 3 && flail(c);
	}

	@Override
	public int attackRoll(CombatContext c, int roll)
	{
		if (Gear.wields(c, Effect.BLISTERWOOD_FLAIL))
		{
			roll = Gear.scale(roll, 105, 100);
		}
		if (efaritay(c) && DamageRules.wieldsSilver(c.getLoadout()))
		{
			roll = Gear.scale(roll, 115, 100);
		}
		return roll;
	}

	@Override
	public int maxHit(CombatContext c, int maxHit, int base)
	{
		if (Gear.wields(c, Effect.BLISTERWOOD_FLAIL))
		{
			maxHit = Gear.scale(maxHit, 125, 100);
		}
		else if (Gear.wields(c, Effect.IVANDIS_FLAIL))
		{
			maxHit = Gear.scale(maxHit, 120, 100);
		}
		if (DamageRules.vampyreTier(c.getMonster()) == 1 && DamageRules.wieldsSilver(c.getLoadout()) && !flail(c))
		{
			maxHit = Gear.scale(maxHit, 110, 100);
		}
		if (efaritay(c) && harmsTier(c))
		{
			maxHit = Gear.scale(maxHit, 110, 100);
		}
		return maxHit;
	}

	@Override
	public void postRoll(CombatContext c, WeightedHit hit, List<WeightedHit> out)
	{
		boolean halved = efaritay(c) && !harmsTier(c) && DamageRules.vampyreTier(c.getMonster()) == 2;
		out.add(halved ? new WeightedHit(hit.getProbability(), hit.getDamage() / 2) : hit);
	}
}
