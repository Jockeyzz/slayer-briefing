package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.SlayerUnlockRequirement;
import java.util.Optional;
import lombok.Value;

/**
 * One item need of a task. Item ids are stat-canonical for equipment (as {@code OwnedItems} holds them) and
 * plain cache ids otherwise, so ownership can be checked with {@code OwnedItems#ownsAny}.
 */
@Value
public class TaskItem
{
	public enum Role
	{
		/** Worn (or carried) to be protected from the monster or its area. */
		PROTECTION,
		/** Used on the monster at low health to kill it. */
		FINISHING,
		/** Needed to reach, lure or be able to fight the monster. */
		ACCESS,
		/** Only these weapons, ammunition or spells can damage the monster; the gear optimiser enforces it. */
		WEAPON,
		/** Helpful but not required. */
		RECOMMENDED,
	}

	/** Slug, unique within the task. */
	String id;
	Role role;
	String label;
	String reason;
	/** Equipment that satisfies the need when worn; the gear optimiser must pick one of them. */
	ImmutableList<Integer> wornItemIds;
	/** Items that satisfy the need when carried (for PROTECTION: on their own, without wearing anything). */
	ImmutableList<Integer> carriedItemIds;
	/** Free-text amount, e.g. "1 per kill"; empty when one is enough. */
	Optional<String> quantity;
	/** The task's monsters this applies to; empty means all of them. */
	ImmutableSet<String> monsterKeys;
	/** When met, the item is not needed (boots of stone after the elite Kourend & Kebos diary). */
	Optional<Requirement> exemptBy;
	/** The slayer reward that uses the item automatically; the item is still needed. */
	Optional<SlayerUnlockRequirement> autoUnlock;
	String source;

	public boolean appliesTo(String monsterKey)
	{
		return monsterKeys.isEmpty() || monsterKeys.contains(monsterKey);
	}

	public boolean isMandatory()
	{
		return role != Role.RECOMMENDED;
	}
}
