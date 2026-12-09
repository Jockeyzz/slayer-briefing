package com.slayercompanion.combat;

import com.google.common.collect.ImmutableMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Layer 3 sweep: every bundled monster whose stats equal the oracle's, attacked by a plain whip, rune crossbow and
 * fire surge (plus the spell of its elemental weakness), off task and without effect items
 * (tools/oracle/sweep.py, {@code golden/effects-sweep.json}). It catches monster-side rules — immunities, damage
 * reductions, weaknesses — the engine would otherwise miss. Same tolerances as the other golden tests.
 *
 * <p>Monsters the engine does not model match the oracle on are listed in {@link #NOT_MODELLED} (by key before the
 * {@code #} and case suffix), each with the reason; they are the monster-side entries of combat/UNSUPPORTED.md, plus
 * two oracle differences where the engine follows the wiki.
 */
public class MonsterSweepDpsTest
{
	private static final Map<String, String> NOT_MODELLED = ImmutableMap.<String, String>builder()
		.put("cave-kraken|melee", "wiki: melee cannot be used on cave kraken (we deal 0); the oracle allows it")
		.put("zombified-spawn|Fire Surge", "magic defence bonus below -64 gives a negative defence roll in the oracle;"
			+ " the engine clamps rolls at 0. DPS differs by under 0.01%")
		.put("acidic-araxyte|ranged", "Araxxor fight: heavy ranged always max hits (not modelled)")
		.put("mirrorback-araxyte|ranged", "Araxxor fight: heavy ranged always max hits (not modelled)")
		.put("giant-rat-scurrius|melee", "Scurrius boss rat: the oracle caps damage at 15; no wiki source found")
		.put("giant-rat-scurrius|ranged", "Scurrius boss rat: the oracle caps damage at 15; no wiki source found")
		.put("giant-rat-scurrius|Fire Surge", "Scurrius boss rat: the oracle caps damage at 15; no wiki source found")
		.put("jal-mejjak|melee", "Inferno healer: the oracle makes it immune to melee; the wiki page states nothing")
		.put("respiratory-system|melee", "Abyssal Sire vents: at least 50% of max hit, halberd/ranged/magic only")
		.put("respiratory-system|ranged", "Abyssal Sire vents: at least 50% of max hit")
		.put("respiratory-system|Fire Surge", "Abyssal Sire vents: at least 50% of max hit")
		.put("tormented-demon|melee", "fire shield and shield-down bonus (A11, not modelled)")
		.put("tormented-demon|ranged", "fire shield and shield-down bonus (A11, not modelled)")
		.put("tormented-demon|Fire Surge", "fire shield and shield-down bonus (A11, not modelled)")
		.put("tormented-demon|Water Surge", "fire shield and shield-down bonus (A11, not modelled)")
		.put("vardorvis|melee", "Defence scales with remaining hitpoints (not modelled)")
		.put("vardorvis|ranged", "Defence scales with remaining hitpoints (not modelled)")
		.build();

	@Test
	public void everyMonsterMatchesOracleOrIsListed()
	{
		List<String> failures = new ArrayList<>();
		int checked = 0;
		for (GoldenCase c : GoldenCase.load("/golden/effects-sweep.json"))
		{
			String[] parts = c.getName().split("\\|");
			String key = parts[0].split("#")[0] + "|" + parts[1];
			if (NOT_MODELLED.containsKey(key))
			{
				continue;
			}
			checked++;
			DpsResult r = GoldenEffectsDpsTest.calculate(c);
			GoldenCase.Expected x = c.getExpected();
			try
			{
				assertTrue(r.isSupported());
				assertEquals("attack roll", x.getAttackRoll(), r.getBreakdown().getAttackRoll());
				assertEquals("defence roll", x.getDefenceRoll(), r.getBreakdown().getDefenceRoll());
				assertEquals("max hit", x.getMaxHit(), r.getMaxHit());
				GoldenEffectsDpsTest.assertClose("accuracy", x.getAccuracy(), r.getAccuracy());
				GoldenEffectsDpsTest.assertClose("dps", x.getDps(), r.getDps());
			}
			catch (AssertionError e)
			{
				failures.add(c.getName() + ": " + e.getMessage());
			}
		}
		assertTrue("sweep too small: " + checked, checked > 4500);
		assertEquals("mismatches:\n" + String.join("\n", failures), 0, failures.size());
	}

	@Test
	public void everyListedExceptionStillDiffers()
	{
		// A listed monster that now matches means the list is stale (or the oracle changed): remove it.
		List<String> stale = new ArrayList<>(NOT_MODELLED.keySet());
		for (GoldenCase c : GoldenCase.load("/golden/effects-sweep.json"))
		{
			String[] parts = c.getName().split("\\|");
			String key = parts[0].split("#")[0] + "|" + parts[1];
			if (!stale.contains(key))
			{
				continue;
			}
			DpsResult r = GoldenEffectsDpsTest.calculate(c);
			GoldenCase.Expected x = c.getExpected();
			boolean differs = x.getMaxHit() != r.getMaxHit() || x.getAttackRoll() != r.getBreakdown().getAttackRoll()
				|| x.getDefenceRoll() != r.getBreakdown().getDefenceRoll()
				|| Math.abs(x.getDps() - r.getDps()) > Math.abs(x.getDps()) * 0.001;
			if (differs)
			{
				stale.remove(key);
			}
		}
		assertEquals("listed but matching the oracle", new ArrayList<String>(), stale);
	}
}
