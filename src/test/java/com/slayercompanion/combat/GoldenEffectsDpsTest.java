package com.slayercompanion.combat;

import com.google.common.collect.ImmutableMap;
import com.slayercompanion.combat.effects.EffectModifierSource;
import com.slayercompanion.data.TestGameData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

/**
 * Layer 3 (docs/TESTING.md): step-09 effects against the wiki DPS calculator run as an oracle
 * (tools/oracle/effects_cases.py, golden.py --effects). Same tolerances as {@link GoldenCoreDpsTest}: max hit, attack
 * speed and both rolls exact; accuracy and DPS within 0.1% relative. Expected values are never edited. Where the
 * oracle and the wiki disagree, the engine follows the wiki and the case is listed in {@link #KNOWN} with the reason
 * and a bound on the difference.
 */
@RunWith(Parameterized.class)
public class GoldenEffectsDpsTest
{
	private static final double RELATIVE_TOLERANCE = 0.001;
	private static final String[] GROUPS = {"slayer", "salve", "weakness", "bane", "rules", "gear", "magic"};

	/** Genuine oracle differences, by case name: the reason, and how far the oracle's DPS may be from ours. */
	private static final Map<String, Known> KNOWN = ImmutableMap.<String, Known>builder()
		// The oracle gives inactive (uncharged) Arclight 70% against demons; the wiki says "Without charges, the
		// bonus is decreased to 60%" (https://oldschool.runescape.wiki/w/Demon_(attribute)). Ours is lower.
		.put("arclight-inactive-demon", Known.lower(0.15))
		.put("arclight-inactive-demon-mask-on", Known.lower(0.15))
		// Flails, silver weapons against tier 1 and the berserker necklace: the oracle multiplies each damage roll
		// (same max hit within 1, slightly lower average); the wiki lists them as max hit multipliers
		// (https://oldschool.runescape.wiki/w/Maximum_melee_hit step three table), which the engine follows.
		.put("ivandis-t1", Known.perRoll())
		.put("ivandis-t2", Known.perRoll())
		.put("ivandis-t3", Known.perRoll())
		.put("blisterwood-efaritay-t1", Known.perRoll())
		.put("blisterwood-efaritay-t2", Known.perRoll())
		.put("blisterwood-efaritay-t3", Known.perRoll())
		.put("blisterwood-t3-mask-efaritay-on", Known.perRoll())
		.put("silverlight-t1", Known.perRoll())
		.put("silverlight-efaritay-t1", Known.perRoll())
		.put("berserker-ketom", Known.perRoll())
		.put("obsidian-set-berserker-ketom", Known.perRoll())
		.put("obsidian-set-berserker-xilak-mid", Known.perRoll())
		.put("obsidian-berserker-mask-on", Known.perRoll())
		// Efaritay's aid gives +10% damage to "weapons that can normally harm that tier", i.e. any weapon against
		// tier 1 (https://oldschool.runescape.wiki/w/Efaritay's_aid, https://oldschool.runescape.wiki/w/Silver_weaponry:
		// "as do regular weapons while Efaritay's aid is worn"); the oracle gives a whip nothing. Ours is higher.
		.put("whip-efaritay-t1", Known.higher(0.1))
		// The oracle reduces Silverlight's damage against tier 2 vampyres; the wiki says silver weapons "deal full
		// damage" to tier 2 (https://oldschool.runescape.wiki/w/Silver_weaponry). Ours is higher.
		.put("silverlight-t2", Known.higher(0.1))
		.put("silverlight-efaritay-t2", Known.higher(1.5))
		// The oracle adds the salve (ei)'s 20% magic accuracy to the smoke staff's 10% (x1.3); no wiki page states how
		// they combine, and the engine multiplies them as it does every other accuracy bonus. DPS within 0.1%.
		.put("smoke-staff-salve-ei", Known.rollOnly())
		.build();

	@Parameterized.Parameter
	public GoldenCase golden;

	@Parameterized.Parameters(name = "{0}")
	public static Collection<Object[]> cases()
	{
		List<Object[]> cases = new ArrayList<>();
		for (String group : GROUPS)
		{
			for (GoldenCase c : GoldenCase.load("/golden/effects-" + group + ".json"))
			{
				cases.add(new Object[]{c});
			}
		}
		return cases;
	}

	@Test
	public void matchesOracle()
	{
		DpsResult r = calculate(golden);
		GoldenCase.Expected x = golden.getExpected();
		assertTrue("unsupported: " + r.getUnsupportedReason(), r.isSupported());
		assertEquals("defence roll", x.getDefenceRoll(), r.getBreakdown().getDefenceRoll());
		assertEquals("attack speed", x.getAttackSpeed(), r.getAttackSpeedTicks());

		String name = golden.getName();
		Known known = KNOWN.get(name);
		if (isMagicDart(name))
		{
			// The oracle does not push a successful 0 up to 1 for Magic Dart; see GoldenCoreDpsTest.
			int max = r.getMaxHit();
			assertEquals("max hit", x.getMaxHit(), max);
			assertEquals("attack roll", x.getAttackRoll(), r.getBreakdown().getAttackRoll());
			assertClose("dps without the 0 -> 1 rule", x.getDps(),
				r.getDps() * (max / 2.0) / (max / 2.0 + 1.0 / (max + 1)));
		}
		else if (known != null)
		{
			known.check(x, r);
		}
		else
		{
			assertEquals("attack roll", x.getAttackRoll(), r.getBreakdown().getAttackRoll());
			assertEquals("max hit", x.getMaxHit(), r.getMaxHit());
			assertClose("accuracy", x.getAccuracy(), r.getAccuracy());
			assertClose("dps", x.getDps(), r.getDps());
		}
	}

	static DpsResult calculate(GoldenCase c)
	{
		DpsCalculator calculator = new DpsCalculator(TestGameData.get().spells(), new EffectModifierSource());
		return calculator.calculate(c.getLoadout(), c.getProfile(), c.getMonster(), c.getAssumptions());
	}

	private static boolean isMagicDart(String name)
	{
		return name.equals("magic-dart-kurask") || name.startsWith("slayers-staff-e-dart-")
			|| name.startsWith("slayers-staff-dart-");
	}

	static void assertClose(String what, double expected, double actual)
	{
		assertEquals(what, expected, actual, Math.abs(expected) * RELATIVE_TOLERANCE);
	}

	/** How a known difference is bounded. */
	private static final class Known
	{
		private final int sign;
		private final double dpsBound;
		private final boolean rollsMatch;
		private final boolean maxWithinOne;

		private Known(int sign, double dpsBound, boolean rollsMatch, boolean maxWithinOne)
		{
			this.sign = sign;
			this.dpsBound = dpsBound;
			this.rollsMatch = rollsMatch;
			this.maxWithinOne = maxWithinOne;
		}

		/** Ours is below the oracle, by at most {@code bound} of its DPS. */
		static Known lower(double bound)
		{
			return new Known(-1, bound, false, false);
		}

		/** Ours is above the oracle, by at most {@code bound} of its DPS. */
		static Known higher(double bound)
		{
			return new Known(1, bound, true, false);
		}

		/** Per-roll versus max-hit multiplier: rolls equal, max hit within 1, DPS within 6%. */
		static Known perRoll()
		{
			return new Known(0, 0.06, true, true);
		}

		/** Only the attack roll differs; everything else within the normal tolerance. */
		static Known rollOnly()
		{
			return new Known(0, RELATIVE_TOLERANCE, false, false);
		}

		void check(GoldenCase.Expected x, DpsResult r)
		{
			if (rollsMatch)
			{
				assertEquals("attack roll", x.getAttackRoll(), r.getBreakdown().getAttackRoll());
			}
			if (maxWithinOne)
			{
				assertTrue("max hit within 1", Math.abs(x.getMaxHit() - r.getMaxHit()) <= 1);
			}
			double relative = (r.getDps() - x.getDps()) / x.getDps();
			assertTrue("dps difference " + relative + " beyond " + dpsBound, Math.abs(relative) <= dpsBound);
			if (sign != 0)
			{
				assertTrue("dps difference has the wrong sign: " + relative, Math.signum(relative) == sign);
			}
		}
	}
}
