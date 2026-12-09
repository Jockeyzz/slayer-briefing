package com.slayercompanion.advice;

import com.slayercompanion.data.SlayerMaster;
import com.slayercompanion.data.TaskKey;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.Value;
import lombok.With;

/** Task name and counts as the game reports them, plus the task's facts from our data. */
@Value
@With
public class TaskHeader
{
	TaskKey task;
	String taskName;
	int remaining;
	OptionalInt initialAmount;
	Optional<SlayerMaster> master;
	/** The master's display name, e.g. "Konar quo Maten". */
	Optional<String> masterName;
	/** Konar's assigned area name. */
	Optional<String> konarArea;
	boolean boss;
	/** Slayer level needed for the task; empty for unknown tasks. */
	OptionalInt slayerLevel;
	/** Combat level of the monster the advice is for. */
	OptionalInt monsterCombatLevel;
}
