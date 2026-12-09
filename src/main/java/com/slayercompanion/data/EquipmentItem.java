package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.requirement.Requirement;
import java.util.Optional;
import lombok.Value;

/**
 * One wearable item version from {@code equipment.json}.
 */
@Value
public class EquipmentItem
{
	int id;
	String name;
	/** Calc version name ("Charged", "Broken", "50", ...); empty when the item has one version. */
	Optional<String> version;
	EquipmentSlot slot;
	AttackBonuses offence;
	DefenceBonuses defence;
	OtherBonuses bonuses;
	/** Attack speed in ticks as the calc data gives it: 0 for non-weapons, -1 for weapons that cannot attack. */
	int speed;
	/** Key into {@link GameData#weaponCategory(String)}; empty for non-weapons and a few weapon-slot oddities. */
	Optional<String> weaponCategory;
	boolean twoHanded;
	/**
	 * Requirements to equip. Known and empty means no source states one; unknown means the sources conflict
	 * (see {@link #requirementCandidates}).
	 */
	Known<ImmutableList<Requirement>> requirements;
	/** Where the requirements came from, e.g. {@code cache+wiki}, {@code inherited:4151}. */
	String requirementsSource;
	/** The conflicting candidates when {@link #requirements} is unknown. */
	Optional<RequirementCandidates> requirementCandidates;
	ImmutableSet<Effect> effects;
	/** Stat-identical base item (calc alias root). */
	int canonicalId;
	String source;

	@Value
	public static class AttackBonuses
	{
		int stab;
		int slash;
		int crush;
		int magic;
		int ranged;
	}

	@Value
	public static class DefenceBonuses
	{
		int stab;
		int slash;
		int crush;
		int magic;
		int ranged;
	}

	@Value
	public static class OtherBonuses
	{
		int strength;
		int rangedStrength;
		/** Magic damage bonus in percent (e.g. 5.0 for the occult necklace). */
		double magicDamage;
		int prayer;
	}

	@Value
	public static class RequirementCandidates
	{
		ImmutableList<Requirement> cache;
		ImmutableList<Requirement> wiki;
	}
}
