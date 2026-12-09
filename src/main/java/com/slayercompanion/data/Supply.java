package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.requirement.Requirement;
import lombok.Value;

/**
 * A group of interchangeable supplies the advice refers to by id (antipoison doses, cannon parts), from
 * {@code task-info.json}. Ids are canonical like {@link TaskItem}'s.
 */
@Value
public class Supply
{
	public static final String ANTIPOISON = "antipoison";
	public static final String ANTIVENOM = "antivenom";
	public static final String POISON_IMMUNITY = "poison-immunity";
	public static final String CANNON_BASE = "cannon-base";
	public static final String CANNON_STAND = "cannon-stand";
	public static final String CANNON_BARRELS = "cannon-barrels";
	public static final String CANNON_FURNACE = "cannon-furnace";
	public static final String CANNONBALLS = "cannonballs";
	public static final String CANNON_QUEST = "cannon-quest";
	public static final String PRAYER_RESTORE = "prayer-restore";
	/** Boosts the DPS can assume (combat Potion enum); each potion names its group. */
	public static final String POTION_ATTACK = "potion-attack";
	public static final String POTION_STRENGTH = "potion-strength";
	public static final String POTION_SUPER_ATTACK = "potion-super-attack";
	public static final String POTION_SUPER_STRENGTH = "potion-super-strength";
	public static final String POTION_SUPER_COMBAT = "potion-super-combat";
	public static final String POTION_RANGING = "potion-ranging";
	public static final String POTION_MAGIC = "potion-magic";
	public static final String IMBUED_HEART = "imbued-heart";
	public static final String SATURATED_HEART = "saturated-heart";
	public static final ImmutableList<String> ALL = ImmutableList.of(ANTIPOISON, ANTIVENOM, POISON_IMMUNITY,
		CANNON_BASE, CANNON_STAND, CANNON_BARRELS, CANNON_FURNACE, CANNONBALLS, CANNON_QUEST, PRAYER_RESTORE,
		POTION_ATTACK, POTION_STRENGTH, POTION_SUPER_ATTACK, POTION_SUPER_STRENGTH, POTION_SUPER_COMBAT, POTION_RANGING,
		POTION_MAGIC, IMBUED_HEART, SATURATED_HEART);

	String id;
	String label;
	String reason;
	ImmutableList<Integer> itemIds;
	ImmutableList<Requirement> requirements;
	String source;
}
