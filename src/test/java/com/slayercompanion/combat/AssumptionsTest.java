package com.slayercompanion.combat;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.CombatStyle;
import java.util.Collections;
import net.runelite.api.Skill;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class AssumptionsTest
{
	@Test
	public void potionBoostsFollowTheWikiFormulas()
	{
		// https://oldschool.runescape.wiki/w/Super_combat_potion: floor(99 * 15/100) + 5 = 19.
		assertEquals(19, Potion.SUPER_COMBAT.boost(Skill.ATTACK, 99));
		assertEquals(19, Potion.SUPER_COMBAT.boost(Skill.STRENGTH, 99));
		assertEquals(0, Potion.SUPER_COMBAT.boost(Skill.RANGED, 99));
		// Ranging potion floor(99/10) + 4 = 13; attack potion floor(75/10) + 3 = 10.
		assertEquals(13, Potion.RANGING.boost(Skill.RANGED, 99));
		assertEquals(10, Potion.ATTACK.boost(Skill.ATTACK, 75));
		// Magic potion is a flat 4; imbued heart floor(99/10) + 1 = 10; saturated heart floor(99/10) + 4 = 13.
		assertEquals(4, Potion.MAGIC.boost(Skill.MAGIC, 99));
		assertEquals(10, Potion.IMBUED_HEART.boost(Skill.MAGIC, 99));
		assertEquals(13, Potion.SATURATED_HEART.boost(Skill.MAGIC, 99));
		assertEquals(5, Potion.SUPER_STRENGTH.boost(Skill.STRENGTH, 1));
	}

	@Test
	public void strongestBoostPerSkillApplies()
	{
		CombatAssumptions a = CombatAssumptions.of(ImmutableList.of(Potion.ATTACK, Potion.SUPER_COMBAT),
			Collections.emptyList());
		assertEquals(19, a.boost(Skill.ATTACK, 99));
		assertEquals(0, CombatAssumptions.NONE.boost(Skill.ATTACK, 99));
	}

	@Test
	public void prayerMultipliersPerStyle()
	{
		CombatAssumptions a = CombatAssumptions.of(Collections.emptyList(),
			ImmutableList.of(Prayer.PIETY, Prayer.RIGOUR, Prayer.AUGURY));
		assertEquals(120, a.accuracyPercent(CombatStyle.MELEE));
		assertEquals(123, a.damagePercent(CombatStyle.MELEE));
		assertEquals(120, a.accuracyPercent(CombatStyle.RANGED));
		assertEquals(123, a.damagePercent(CombatStyle.RANGED));
		assertEquals(125, a.accuracyPercent(CombatStyle.MAGIC));
		assertEquals(40, a.magicDamagePermille());
		assertEquals(100, CombatAssumptions.NONE.accuracyPercent(CombatStyle.MELEE));
	}

	@Test
	public void separateMeleePrayersCombine()
	{
		CombatAssumptions a = CombatAssumptions.of(Collections.emptyList(),
			ImmutableList.of(Prayer.INCREDIBLE_REFLEXES, Prayer.ULTIMATE_STRENGTH));
		assertEquals(115, a.accuracyPercent(CombatStyle.MELEE));
		assertEquals(115, a.damagePercent(CombatStyle.MELEE));
		assertEquals(100, a.accuracyPercent(CombatStyle.RANGED));
	}
}
