package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.requirement.Requirement;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.Value;

/**
 * A damaging combat spell from {@code spells.json}.
 */
@Value
public class Spell
{
	String name;
	Spellbook spellbook;
	/** Empty when the max hit scales with Magic; then {@link #maxHitFormula} names the formula. */
	OptionalInt baseMaxHit;
	/** Formula id, e.g. {@code MAGIC_DART}; empty for fixed-max-hit spells. */
	Optional<String> maxHitFormula;
	Optional<Element> element;
	int magicLevel;
	OptionalInt slayerLevel;
	ImmutableList<RuneCost> runes;
	/** Any one of these must be wielded; empty if no weapon is required. */
	ImmutableList<Integer> requiredWeaponIds;
	ImmutableList<Requirement> requirements;
	boolean multiTarget;
	/** Monster attribute the spell is specialised against (demonbane spells). */
	Optional<MonsterAttribute> targetAttribute;
	ImmutableList<String> sources;

	@Value
	public static class RuneCost
	{
		int itemId;
		String name;
		int quantity;
	}
}
