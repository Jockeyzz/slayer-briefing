package com.slayercompanion.combat;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.CombatStyle;
import java.util.Collection;
import lombok.Value;
import lombok.With;
import net.runelite.api.Skill;

/**
 * What the DPS calculation assumes beyond gear and levels: active potions, offensive prayers and the situation (on a
 * slayer task, in the Wilderness). Potions and prayers come from the config ({@code AdviceOptionsFactory});
 * {@link #NONE} is the default. Prayers are calculation inputs only, never shown as advice (Jagex's third-party client
 * guidelines).
 */
@Value
@With
public class CombatAssumptions
{
	/**
	 * No potions or prayers, on a slayer task, outside the Wilderness. On task because the plugin calculates for the
	 * player's current task; whoever knows better (a Konar task outside its area) sets it with {@link #withOnSlayerTask}.
	 */
	public static final CombatAssumptions NONE = new CombatAssumptions(ImmutableSet.of(), ImmutableSet.of(), true,
		false);

	ImmutableSet<Potion> potions;
	ImmutableSet<Prayer> prayers;
	/** The target counts for the player's slayer task (slayer helmet, slayer's staff (e)). */
	boolean onSlayerTask;
	/** The fight is in the Wilderness (Wilderness weapons). */
	boolean inWilderness;

	/** On task, outside the Wilderness. */
	public static CombatAssumptions of(Collection<Potion> potions, Collection<Prayer> prayers)
	{
		return new CombatAssumptions(ImmutableSet.copyOf(potions), ImmutableSet.copyOf(prayers), true, false);
	}

	/**
	 * The potion boost to {@code skill}. Boosts of the same skill do not add up in the game (a later dose
	 * replaces the boost), so the largest one applies.
	 */
	public int boost(Skill skill, int realLevel)
	{
		int best = 0;
		for (Potion potion : potions)
		{
			best = Math.max(best, potion.boost(skill, realLevel));
		}
		return best;
	}

	/**
	 * Accuracy-level multiplier in percent for {@code style}. Prayers boosting the same stat cannot be active
	 * together in the game; if several are assumed, the strongest applies.
	 */
	public int accuracyPercent(CombatStyle style)
	{
		int best = 100;
		for (Prayer prayer : prayers)
		{
			if (prayer.getCombatStyle() == style)
			{
				best = Math.max(best, prayer.getAccuracyPercent());
			}
		}
		return best;
	}

	/** Strength-level multiplier in percent for melee or ranged; see {@link #accuracyPercent}. */
	public int damagePercent(CombatStyle style)
	{
		int best = 100;
		for (Prayer prayer : prayers)
		{
			if (prayer.getCombatStyle() == style)
			{
				best = Math.max(best, prayer.getDamagePercent());
			}
		}
		return best;
	}

	/** Magic damage from the strongest assumed magic prayer, in tenths of a percent. */
	public int magicDamagePermille()
	{
		int best = 0;
		for (Prayer prayer : prayers)
		{
			best = Math.max(best, prayer.getMagicDamagePermille());
		}
		return best;
	}
}
