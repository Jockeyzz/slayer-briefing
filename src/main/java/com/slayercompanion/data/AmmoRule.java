package com.slayercompanion.data;

import com.google.common.collect.ImmutableSet;
import lombok.Value;

/**
 * Which ammunition a bow or crossbow fires, from {@code ammo.json} (wiki Bow, Crossbow (weapon), Arrows and
 * Ammunition pages). Weapons without a rule have unknown ammunition.
 */
@Value
public class AmmoRule
{
	int weaponId;
	/** False for weapons that use charges or make their own ammunition (crystal bow, Craw's bow). */
	boolean firesAmmo;
	/** Ammo-slot item ids the weapon fires; empty when {@link #firesAmmo} is false. */
	ImmutableSet<Integer> ammoIds;
	/** The wiki's wording, e.g. "Up to [[rune arrows]]". */
	String rule;
	String source;

	public boolean fires(int ammoId)
	{
		return ammoIds.contains(ammoId);
	}
}
