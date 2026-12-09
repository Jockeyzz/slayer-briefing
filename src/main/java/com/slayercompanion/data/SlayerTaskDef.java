package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.requirement.Requirement;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.Value;

/**
 * A slayer task definition from {@code tasks.json} (game cache tables plus wiki gap-filling).
 */
@Value
public class SlayerTaskDef
{
	TaskKey key;
	/** In-game task name ({@code COL_NAME_UPPERCASE}). */
	String name;
	boolean boss;
	/** Slayer level to be assigned; 1 when the cache states none. */
	int slayerLevel;
	/** Combat level to be assigned; 0 when the cache states none. */
	int combatLevel;
	ImmutableList<Requirement> otherRequirements;
	Optional<TaskExtension> extension;
	/** Empty for boss sub-tasks and for task ids no master assigns directly. */
	ImmutableList<MasterAssignment> masters;
	/** Keys into {@link GameData#monster(String)}; empty only for the generic boss task. */
	ImmutableList<String> monsterKeys;
	/** The variant used for a task's facts; empty only for the generic boss task. */
	Optional<String> representativeKey;
	String source;

	@Value
	public static class TaskExtension
	{
		Requirement unlock;
		int min;
		int max;
		boolean additive;
	}

	@Value
	public static class MasterAssignment
	{
		SlayerMaster master;
		int weight;
		/** Empty when the player picks the amount (boss tasks). */
		OptionalInt min;
		OptionalInt max;
		Optional<Requirement> unlock;
		/** Konar's possible areas ({@link KonarArea} ids); empty for other masters. */
		ImmutableList<Integer> konarAreaIds;
		/** Mortimer's task modifiers. */
		ImmutableList<TaskModifier> modifiers;
	}

	@Value
	public static class TaskModifier
	{
		String modifier;
		int min;
		int max;
	}
}
