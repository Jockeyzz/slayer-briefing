package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import lombok.Value;

/**
 * One monster version from {@code monsters.json}: stats from the wiki DPS calculator data, the rest from the wiki.
 */
@Value
public class Monster
{
	/** Stable key: page slug, plus {@code #version-slug} for multi-version pages. */
	String key;
	String name;
	/** Wiki version name; empty for single-version monsters. */
	Optional<String> version;
	ImmutableList<Integer> npcIds;
	int combatLevel;
	int size;
	int attackSpeed;
	MonsterSkills skills;
	MonsterOffence offence;
	MonsterDefence defence;
	ImmutableSet<MonsterAttribute> attributes;
	Optional<Weakness> weakness;
	/** Normalised attack styles; may be empty when the wiki states none. */
	ImmutableList<AttackStyle> attackStyles;
	/** The wiki's attack style strings, for display when normalisation lost detail. */
	ImmutableList<String> attackStylesRaw;
	/** The wiki's max hit text, e.g. {@code "21 (Melee)"}. */
	String maxHitRaw;
	Poison poison;
	/** The wiki's poison text; empty when the wiki has none (poison is then UNKNOWN). */
	Optional<String> poisonRaw;
	/** Empty when the wiki states no slayer level; the task's level then applies. */
	OptionalInt slayerLevel;
	/** Empty when unknown. */
	OptionalDouble slayerXp;
	TriState cannonImmune;
	Optional<BurnImmunity> burnImmunity;
	/** Slayer task ids this monster counts for; bosses include 98. */
	ImmutableList<Integer> taskIds;
	String source;

	@Value
	public static class MonsterSkills
	{
		int hitpoints;
		int attack;
		int strength;
		int defence;
		int magic;
		int ranged;
	}

	@Value
	public static class MonsterOffence
	{
		int attack;
		int strength;
		int ranged;
		int rangedStrength;
		int magic;
		int magicStrength;
	}

	@Value
	public static class MonsterDefence
	{
		int stab;
		int slash;
		int crush;
		int magic;
		int rangedLight;
		int rangedStandard;
		int rangedHeavy;
		int flatArmour;
	}

	@Value
	public static class Weakness
	{
		Element element;
		int percent;
	}
}
