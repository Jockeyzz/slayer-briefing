package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.Monster;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds a monster's weak spot. Defence bonuses alone mislead, because an NPC defends against magic with its
 * Magic level and against everything else with its Defence level, so types are compared by defence roll:
 * {@code (level + 9) * (bonus + 64)} (https://oldschool.runescape.wiki/w/Damage_per_second/Melee,
 * https://oldschool.runescape.wiki/w/Damage_per_second/Magic).
 *
 * <p>The weakest types are those within {@link #TIE} of the lowest roll. The weakness is "meaningful" only when
 * the lowest roll is at most {@link #MEANINGFUL} of the highest: below that spread, choosing a style for its
 * attack type gains little accuracy, and showing a "weakness" would just add noise. Both thresholds are plugin
 * presentation choices, not game facts.
 */
public final class WeaknessAnalyzer
{
	/** Types within 5% of the lowest roll count as equally weak. */
	static final double TIE = 1.05;
	/** The lowest roll must be at most 85% of the highest to be worth showing. */
	static final double MEANINGFUL = 0.85;

	private WeaknessAnalyzer()
	{
	}

	public static WeaknessSummary analyze(Monster monster)
	{
		Monster.MonsterDefence d = monster.getDefence();
		Map<DefenceType, Integer> bonuses = new EnumMap<>(DefenceType.class);
		bonuses.put(DefenceType.STAB, d.getStab());
		bonuses.put(DefenceType.SLASH, d.getSlash());
		bonuses.put(DefenceType.CRUSH, d.getCrush());
		bonuses.put(DefenceType.MAGIC, d.getMagic());
		bonuses.put(DefenceType.RANGED_LIGHT, d.getRangedLight());
		bonuses.put(DefenceType.RANGED_STANDARD, d.getRangedStandard());
		bonuses.put(DefenceType.RANGED_HEAVY, d.getRangedHeavy());

		Map<DefenceType, Long> rolls = new EnumMap<>(DefenceType.class);
		for (Map.Entry<DefenceType, Integer> e : bonuses.entrySet())
		{
			int level = e.getKey() == DefenceType.MAGIC ? monster.getSkills().getMagic() : monster.getSkills().getDefence();
			// A roll cannot go below zero; very negative bonuses (below -64) all mean "no defence".
			rolls.put(e.getKey(), Math.max(0L, (long) (level + 9) * (e.getValue() + 64)));
		}
		long min = rolls.values().stream().min(Long::compare).orElse(0L);
		long max = rolls.values().stream().max(Long::compare).orElse(0L);
		List<DefenceType> weakest = new ArrayList<>();
		for (Map.Entry<DefenceType, Long> e : rolls.entrySet())
		{
			if (e.getValue() <= min * TIE)
			{
				weakest.add(e.getKey());
			}
		}
		weakest.sort(Comparator.comparingLong(rolls::get));
		boolean meaningful = max > 0 && min <= max * MEANINGFUL;
		Optional<Monster.Weakness> elemental = monster.getWeakness().filter(w -> w.getPercent() > 0);
		return new WeaknessSummary(ImmutableMap.copyOf(bonuses), ImmutableList.copyOf(weakest), meaningful, elemental);
	}
}
