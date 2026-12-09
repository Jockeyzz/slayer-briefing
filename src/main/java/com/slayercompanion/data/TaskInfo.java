package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import lombok.Value;

/**
 * Curated per-task knowledge from {@code task-info.json}: items the task needs (protection, finishing, access,
 * weapon restrictions) and short tips. Regular tasks are sourced from the wiki's "Required Items" column
 * (https://oldschool.runescape.wiki/w/Slayer_task#List_of_assignments), boss sub-tasks from each boss page.
 */
@Value
public class TaskInfo
{
	TaskKey task;
	String name;
	ImmutableList<TaskItem> items;
	ImmutableList<Note> notes;
	String source;

	/** A one-line tip in our own words, with the page it comes from. */
	@Value
	public static class Note
	{
		String text;
		String source;
	}
}
