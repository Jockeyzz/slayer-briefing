package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import lombok.Value;

/**
 * A weapon category and its attack styles, from {@code weapon-styles.json} (wiki Module:CombatStyles).
 */
@Value
public class WeaponCategory
{
	/** Data key, e.g. {@code WHIP}, {@code 2H_SWORD}; referenced by {@link EquipmentItem#getWeaponCategory()}. */
	String key;
	String name;
	CategoryCombat combat;
	ImmutableList<WeaponStyle> styles;
}
