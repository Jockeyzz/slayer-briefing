package com.slayercompanion.advice;

import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.gear.GearResult;
import com.slayercompanion.gear.StyleLoadout;
import java.util.Optional;
import lombok.Value;

/** The recommended loadouts and the inputs they were computed with (shown as assumptions, never as advice). */
@Value
public class GearAdvice
{
	GearResult result;
	/** Assumed boosts and prayers used for the DPS numbers. */
	CombatAssumptions assumptions;
	/** False when the slayer helmet / black mask bonus does not apply (Konar task outside her area). */
	boolean onTask;

	public Optional<StyleLoadout> best()
	{
		return result.getBest();
	}

	public Optional<CombatStyle> bestStyle()
	{
		return result.getBest().map(s -> s.getDps().getCombatStyle());
	}
}
