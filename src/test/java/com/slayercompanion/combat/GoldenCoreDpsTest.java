package com.slayercompanion.combat;

import com.slayercompanion.combat.effects.EffectModifierSource;
import com.slayercompanion.data.TestGameData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

/**
 * Layer 3 (docs/TESTING.md): core formulas against the wiki DPS calculator run as an oracle
 * (tools/oracle/golden.py), run with the real {@link EffectModifierSource}. Tolerances: max hit, attack speed, attack roll and defence roll exact; accuracy and DPS
 * within 0.1% relative. Expected values are never edited; a disagreement is investigated and explained here.
 */
@RunWith(Parameterized.class)
public class GoldenCoreDpsTest
{
	private static final double RELATIVE_TOLERANCE = 0.001;

	@Parameterized.Parameter
	public GoldenCase golden;

	@Parameterized.Parameters(name = "{0}")
	public static Collection<Object[]> cases()
	{
		List<Object[]> cases = new ArrayList<>();
		for (String group : new String[]{"melee", "ranged", "magic"})
		{
			for (GoldenCase c : GoldenCase.load("/golden/core-" + group + ".json"))
			{
				cases.add(new Object[]{c});
			}
		}
		return cases;
	}

	@Test
	public void matchesOracle()
	{
		// With the real effects: core cases carry no effect items apart from powered staves, whose Sanguinesti life
		// leech the oracle includes.
		DpsCalculator calculator = new DpsCalculator(TestGameData.get().spells(), new EffectModifierSource());
		DpsResult r = calculator.calculate(golden.getLoadout(), golden.getProfile(), golden.getMonster(),
			golden.getAssumptions());
		GoldenCase.Expected x = golden.getExpected();
		assertTrue("unsupported: " + r.getUnsupportedReason(), r.isSupported());
		assertEquals("attack roll", x.getAttackRoll(), r.getBreakdown().getAttackRoll());
		assertEquals("defence roll", x.getDefenceRoll(), r.getBreakdown().getDefenceRoll());
		assertEquals("attack speed", x.getAttackSpeed(), r.getAttackSpeedTicks());
		assertClose("accuracy", x.getAccuracy(), r.getAccuracy());

		String name = golden.getName();
		if (name.startsWith("magic-dart-"))
		{
			// Genuine oracle difference. The oracle averages Magic Dart hits as max/2, i.e. it does not push a
			// successful 0 up to 1 for this spell (its other spells, and all melee/ranged, do). The wiki states the
			// rule for every player hit with no exception (https://oldschool.runescape.wiki/w/Successful_hit,
			// stage 2), so we keep it. The whole difference must be exactly that rule.
			int max = r.getMaxHit();
			assertEquals("max hit", x.getMaxHit(), max);
			assertClose("dps without the 0 -> 1 rule", x.getDps(), r.getDps() * (max / 2.0) / (max / 2.0 + 1.0 / (max + 1)));
		}
		else
		{
			assertEquals("max hit", x.getMaxHit(), r.getMaxHit());
			assertClose("dps", x.getDps(), r.getDps());
		}
	}

	private static void assertClose(String what, double expected, double actual)
	{
		assertEquals(what, expected, actual, Math.abs(expected) * RELATIVE_TOLERANCE);
	}
}
