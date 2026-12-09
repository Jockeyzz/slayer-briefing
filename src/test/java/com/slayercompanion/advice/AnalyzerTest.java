package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.Element;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Monster.MonsterDefence;
import com.slayercompanion.data.Monster.MonsterSkills;
import com.slayercompanion.data.Poison;
import com.slayercompanion.data.TestGameData;
import java.util.Locale;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** {@link WeaknessAnalyzer} and {@link ThreatAnalyzer}. */
public class AnalyzerTest
{
	private final GameData data = TestGameData.get();
	private final Monster base = data.monster("fire-giant#level-104").get();

	@Test
	public void weakestTypeByDefenceRoll()
	{
		// Defence 100, magic level 100: rolls follow the bonuses. Slash is clearly lowest.
		Monster m = with(skills(100, 100), defence(50, 0, 50, 50, 50, 50, 50), Optional.empty());
		WeaknessSummary w = WeaknessAnalyzer.analyze(m);
		assertEquals(ImmutableList.of(DefenceType.SLASH), w.getWeakest());
		assertTrue(w.isMeaningful());
		assertTrue(w.hasAny());
	}

	@Test
	public void magicUsesTheMagicLevel()
	{
		// Equal bonuses, but magic level 1 vs Defence 200: magic is the weak spot (wiki DPS/Magic).
		Monster m = with(skills(200, 1), defence(0, 0, 0, 0, 0, 0, 0), Optional.empty());
		assertEquals(ImmutableList.of(DefenceType.MAGIC), WeaknessAnalyzer.analyze(m).getWeakest());
	}

	@Test
	public void tiesWithinFivePercentAreAllWeakest()
	{
		// (100+9)*(64+0) vs (100+9)*(64+3): 3/64 = 4.7% apart -> both weakest; heavy ranged at +100 is far above.
		Monster m = with(skills(100, 100), defence(0, 3, 100, 100, 100, 100, 100), Optional.empty());
		assertEquals(ImmutableList.of(DefenceType.STAB, DefenceType.SLASH), WeaknessAnalyzer.analyze(m).getWeakest());
	}

	@Test
	public void smallSpreadIsNotMeaningful()
	{
		// Lowest roll (64) vs highest (64+10=74): 86% > 85% -> none meaningful.
		Monster m = with(skills(50, 50), defence(0, 10, 10, 10, 10, 10, 10), Optional.empty());
		WeaknessSummary w = WeaknessAnalyzer.analyze(m);
		assertFalse(w.isMeaningful());
		assertFalse(w.hasAny());
		// 64 vs 64+12=76: 84% -> meaningful.
		assertTrue(WeaknessAnalyzer.analyze(with(skills(50, 50), defence(0, 12, 12, 12, 12, 12, 12), Optional.empty()))
			.isMeaningful());
	}

	@Test
	public void elementalWeaknessIsKeptAndRangedIsShortened()
	{
		Monster m = with(skills(100, 100), defence(100, 100, 100, 100, 0, 0, 0),
			Optional.of(new Monster.Weakness(Element.WATER, 50)));
		WeaknessSummary w = WeaknessAnalyzer.analyze(m);
		assertEquals(ImmutableList.of("Ranged"), w.weakestNames());
		assertEquals(Element.WATER, w.getElemental().get().getElement());
		Monster zero = with(skills(100, 100), defence(0, 0, 0, 0, 0, 0, 0), Optional.of(new Monster.Weakness(Element.AIR, 0)));
		assertFalse(WeaknessAnalyzer.analyze(zero).getElemental().isPresent());
	}

	@Test
	public void threatKeepsWikiFactsAndDropsNonStyles()
	{
		Monster vorkath = data.monster("vorkath#post-quest").get();
		ThreatSummary t = ThreatAnalyzer.analyze(vorkath);
		assertEquals(ImmutableList.of("Slash", "Magic", "Ranged", "Dragonfire"), t.getAttackStyles());
		assertEquals(Poison.VENOM, t.getPoison());
		assertEquals(vorkath.getMaxHitRaw(), t.getMaxHit());

		Monster silent = new Monster(base.getKey(), base.getName(), base.getVersion(), base.getNpcIds(),
			base.getCombatLevel(), base.getSize(), base.getAttackSpeed(), base.getSkills(), base.getOffence(),
			base.getDefence(), base.getAttributes(), base.getWeakness(), ImmutableList.of(), ImmutableList.of("N/A"),
			" ", Poison.UNKNOWN, Optional.empty(), base.getSlayerLevel(), base.getSlayerXp(), base.getCannonImmune(),
			base.getBurnImmunity(), base.getTaskIds(), base.getSource());
		ThreatSummary s = ThreatAnalyzer.analyze(silent);
		assertTrue(s.getAttackStyles().isEmpty());
		assertEquals("unknown", s.getMaxHit());
	}

	private Monster with(MonsterSkills skills, MonsterDefence defence, Optional<Monster.Weakness> weakness)
	{
		return new Monster(base.getKey(), base.getName(), base.getVersion(), base.getNpcIds(), base.getCombatLevel(),
			base.getSize(), base.getAttackSpeed(), skills, base.getOffence(), defence, base.getAttributes(), weakness,
			base.getAttackStyles(), base.getAttackStylesRaw(), base.getMaxHitRaw(), base.getPoison(), base.getPoisonRaw(),
			base.getSlayerLevel(), base.getSlayerXp(), base.getCannonImmune(), base.getBurnImmunity(), base.getTaskIds(),
			base.getSource());
	}

	private static MonsterSkills skills(int defence, int magic)
	{
		return new MonsterSkills(100, 1, 1, defence, magic, 1);
	}

	@Test
	public void attackStylesNeverMentionPrayer()
	{
		// The wiki writes "Magic (100% prayer penetration)" for the Kraken; the style stays, the prayer note goes.
		GameData data = TestGameData.get();
		Monster kraken = data.monsters().stream().filter(m -> m.getName().equals("Kraken")).findFirst().get();
		assertEquals(ImmutableList.of("Magic"), ThreatAnalyzer.analyze(kraken).getAttackStyles());
		for (Monster m : data.monsters())
		{
			for (String style : ThreatAnalyzer.analyze(m).getAttackStyles())
			{
				assertFalse(m.getKey() + ": " + style, style.toLowerCase(Locale.ROOT).matches(".*\\bpray.*"));
			}
		}
	}

	@Test
	public void maxHitsNeverMentionPrayer()
	{
		// The wiki gives Verac "23 (Stab), 15 (Protect from Melee)": the second value is about a prayer and goes.
		GameData data = TestGameData.get();
		assertEquals("23 (Stab)", ThreatAnalyzer.analyze(data.monster("verac-the-defiled").get()).getMaxHit());
		assertEquals("unknown", ThreatAnalyzer.withoutPrayerValues("15 (Protect from Melee)"));
		for (Monster m : data.monsters())
		{
			String maxHit = ThreatAnalyzer.analyze(m).getMaxHit().toLowerCase(Locale.ROOT);
			assertFalse(m.getKey() + ": " + maxHit, maxHit.matches(".*\\b(pray|protect).*"));
		}
	}

	private static MonsterDefence defence(int stab, int slash, int crush, int magic, int light, int standard, int heavy)
	{
		return new MonsterDefence(stab, slash, crush, magic, light, standard, heavy, 0);
	}
}
