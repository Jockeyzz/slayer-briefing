package com.slayercompanion.combat;

import com.slayercompanion.data.AttackType;
import lombok.Value;

/**
 * Summed equipment bonuses of a loadout, as the equipment screen shows them.
 */
@Value
public class EquipmentTotals
{
	int stab;
	int slash;
	int crush;
	int magic;
	int ranged;
	int strength;
	int rangedStrength;
	/**
	 * Magic damage in tenths of a percent. The data stores percent with one decimal (calc {@code magic_str} / 10), so
	 * tenths keep the magic max-hit pool exact in integers.
	 */
	int magicDamagePermille;
	int prayer;

	/** The attack bonus used by an attack of {@code type}. */
	public int attackBonus(AttackType type)
	{
		switch (type)
		{
			case STAB:
				return stab;
			case SLASH:
				return slash;
			case CRUSH:
				return crush;
			case RANGED:
				return ranged;
			case MAGIC:
				return magic;
			default:
				throw new IllegalArgumentException("no attack bonus for " + type);
		}
	}
}
