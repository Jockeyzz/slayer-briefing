package com.slayercompanion.gear;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.EquipmentSlot;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * Task constraints the optimiser must satisfy. Every loadout it returns can also damage the
 * monster ({@code DamageRules#canDamage}); that constraint is always on.
 */
@Value
@Builder(toBuilder = true)
public class GearConstraints
{
	public static final GearConstraints NONE = GearConstraints.builder().build();

	@NonNull
	@Builder.Default
	ImmutableList<RequiredItems> required = ImmutableList.of();
	@NonNull
	@Builder.Default
	ImmutableSet<Integer> forbiddenItemIds = ImmutableSet.of();
	/** Weapon category keys that must not be used, e.g. {@code SALAMANDER}. */
	@NonNull
	@Builder.Default
	ImmutableSet<String> forbiddenWeaponCategories = ImmutableSet.of();
	/** Slots fixed to one item id. */
	@NonNull
	@Builder.Default
	ImmutableMap<EquipmentSlot, Integer> lockedSlots = ImmutableMap.of();
}
