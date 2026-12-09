package com.slayercompanion.combat;

import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.Monster;
import com.slayercompanion.player.PlayerProfile;
import static com.slayercompanion.combat.CombatFixtures.allLevels;
import static com.slayercompanion.combat.CombatFixtures.bonusItem;
import static com.slayercompanion.combat.CombatFixtures.calculator;
import static com.slayercompanion.combat.CombatFixtures.item;
import static com.slayercompanion.combat.CombatFixtures.loadout;
import static com.slayercompanion.combat.CombatFixtures.monster;
import static com.slayercompanion.combat.CombatFixtures.style;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Monotonicity over wide input ranges, for each combat style: more strength never lowers the max hit, more
 * accuracy never lowers the hit chance, more monster defence never raises it.
 */
public class DpsPropertyTest
{
	private static final int[] LEVELS = {1, 20, 45, 70, 85, 99};
	private static final Monster BASE = monster("abyssal-demon#standard");

	/** Weapon + one bonus item per style; the bonus item is varied. */
	private enum Kind
	{
		MELEE, RANGED, MAGIC
	}

	private static Loadout loadoutFor(Kind kind, EquipmentItem bonus)
	{
		switch (kind)
		{
			case MELEE:
				return loadout(style("WHIP", "Lash"), item(4151), bonus);
			case RANGED:
				return loadout(style("BOW", "Rapid"), item(861), item(892), bonus);
			default:
				return loadout(style("POWERED_STAFF", "Accurate"), item(11905), bonus);
		}
	}

	private static EquipmentItem damageItem(Kind kind, int amount)
	{
		return kind == Kind.MELEE ? bonusItem(EquipmentSlot.NECK, 0, amount, 0, 0, 0, 0)
			: kind == Kind.RANGED ? bonusItem(EquipmentSlot.NECK, 0, 0, 0, amount, 0, 0)
			: bonusItem(EquipmentSlot.NECK, 0, 0, 0, 0, 0, amount / 2.0);
	}

	private static EquipmentItem accuracyItem(Kind kind, int amount)
	{
		return kind == Kind.MELEE ? bonusItem(EquipmentSlot.NECK, amount, 0, 0, 0, 0, 0)
			: kind == Kind.RANGED ? bonusItem(EquipmentSlot.NECK, 0, 0, amount, 0, 0, 0)
			: bonusItem(EquipmentSlot.NECK, 0, 0, 0, 0, amount, 0);
	}

	@Test
	public void moreStrengthNeverLowersMaxHit()
	{
		for (Kind kind : Kind.values())
		{
			for (int level : LEVELS)
			{
				PlayerProfile p = allLevels(level);
				int previous = -1;
				for (int bonus = -60; bonus <= 300; bonus += 3)
				{
					int max = calculator().calculate(loadoutFor(kind, damageItem(kind, bonus)), p, BASE,
						CombatAssumptions.NONE).getMaxHit();
					assertTrue(kind + " level " + level + " bonus " + bonus, max >= previous);
					previous = max;
				}
			}
		}
	}

	@Test
	public void moreAccuracyNeverLowersHitChance()
	{
		for (Kind kind : Kind.values())
		{
			for (int level : LEVELS)
			{
				PlayerProfile p = allLevels(level);
				double previous = -1;
				for (int bonus = -200; bonus <= 400; bonus += 5)
				{
					double hit = calculator().calculate(loadoutFor(kind, accuracyItem(kind, bonus)), p, BASE,
						CombatAssumptions.NONE).getAccuracy();
					assertTrue(kind + " level " + level + " bonus " + bonus, hit >= previous);
					assertTrue(hit >= 0 && hit <= 1);
					previous = hit;
				}
			}
		}
	}

	@Test
	public void moreMonsterDefenceNeverRaisesHitChance()
	{
		PlayerProfile p = allLevels(80);
		for (Kind kind : Kind.values())
		{
			Loadout l = loadoutFor(kind, accuracyItem(kind, 50));
			for (int bonus = -60; bonus <= 300; bonus += 20)
			{
				double previous = 2;
				for (int defence = 1; defence <= 400; defence += 7)
				{
					// Magic defends with the Magic level; vary both so every style sees a higher defence.
					Monster m = CombatFixtures.withDefence(BASE, defence, defence, bonus, 0);
					double hit = calculator().calculate(l, p, m, CombatAssumptions.NONE).getAccuracy();
					assertTrue(kind + " defence " + defence + " bonus " + bonus, hit <= previous);
					previous = hit;
				}
			}
		}
	}

	@Test
	public void moreMonsterDefenceBonusNeverRaisesHitChance()
	{
		PlayerProfile p = allLevels(80);
		for (Kind kind : Kind.values())
		{
			Loadout l = loadoutFor(kind, accuracyItem(kind, 50));
			double previous = 2;
			for (int bonus = -60; bonus <= 400; bonus += 4)
			{
				double hit = calculator().calculate(l, p, CombatFixtures.withDefence(BASE, 150, 150, bonus, 0),
					CombatAssumptions.NONE).getAccuracy();
				assertTrue(kind + " bonus " + bonus, hit <= previous);
				previous = hit;
			}
		}
	}
}
