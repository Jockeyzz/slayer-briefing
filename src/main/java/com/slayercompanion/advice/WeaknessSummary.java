package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.Monster;
import java.util.Optional;
import lombok.Value;

/** Where the monster's defence is lowest, and its elemental weakness. Rule: {@link WeaknessAnalyzer}. */
@Value
public class WeaknessSummary
{
	/** Defence bonus per type, for the panel's breakdown. */
	ImmutableMap<DefenceType, Integer> bonuses;
	/** Types with the lowest defence roll (ties within 5%), weakest first. */
	ImmutableList<DefenceType> weakest;
	/** False when the defence rolls are too close for the weakest type to matter ("none meaningful"). */
	boolean meaningful;
	Optional<Monster.Weakness> elemental;

	/** Display names of the weakest types, with the three ranged types shortened to "Ranged" when all are weakest. */
	public ImmutableList<String> weakestNames()
	{
		ImmutableList.Builder<String> out = ImmutableList.builder();
		boolean allRanged = weakest.contains(DefenceType.RANGED_LIGHT) && weakest.contains(DefenceType.RANGED_STANDARD)
			&& weakest.contains(DefenceType.RANGED_HEAVY);
		boolean rangedDone = false;
		for (DefenceType t : weakest)
		{
			boolean ranged = t == DefenceType.RANGED_LIGHT || t == DefenceType.RANGED_STANDARD
				|| t == DefenceType.RANGED_HEAVY;
			if (allRanged && ranged)
			{
				if (!rangedDone)
				{
					out.add("Ranged");
					rangedDone = true;
				}
			}
			else
			{
				out.add(t.getDisplayName());
			}
		}
		return out.build();
	}

	/** True when there is anything worth a line in the overlay. */
	public boolean hasAny()
	{
		return meaningful || elemental.isPresent();
	}
}
