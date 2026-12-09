package com.slayercompanion;

import com.slayercompanion.advice.IronmanMode;
import com.slayercompanion.config.MagicBoost;
import com.slayercompanion.config.MagicPrayers;
import com.slayercompanion.config.MeleeBoost;
import com.slayercompanion.config.MeleePrayers;
import com.slayercompanion.config.RangedBoost;
import com.slayercompanion.config.RangedPrayers;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

/**
 * Every key here is permanent once shipped (players' saved settings are stored under it). Names and descriptions
 * may change; keys may not.
 */
@ConfigGroup(SlayerCompanionConfig.GROUP)
public interface SlayerCompanionConfig extends Config
{
	String GROUP = "slayercompanion";
	String SHOW_OVERLAY = "showOverlay";

	// ---- Overlay ----

	@ConfigSection(
		name = "Overlay",
		description = "The in-game box with your task's essentials",
		position = 10
	)
	String OVERLAY_SECTION = "overlay";

	@ConfigItem(
		keyName = SHOW_OVERLAY,
		name = "Show overlay",
		description = "Show the task box in the game view. The side panel is not affected.",
		section = OVERLAY_SECTION,
		position = 10
	)
	default boolean showOverlay()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayLocation",
		name = "Location",
		description = "Show the best location and its travel time.",
		section = OVERLAY_SECTION,
		position = 11
	)
	default boolean overlayLocation()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayRoute",
		name = "Route",
		description = "Show how to get to the location (only together with the location line).",
		section = OVERLAY_SECTION,
		position = 12
	)
	default boolean overlayRoute()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayAttacks",
		name = "Attack styles",
		description = "Show what the monster attacks with and whether it poisons.",
		section = OVERLAY_SECTION,
		position = 13
	)
	default boolean overlayAttacks()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayWeakness",
		name = "Weakness",
		description = "Show the monster's weakest defence and elemental weakness.",
		section = OVERLAY_SECTION,
		position = 14
	)
	default boolean overlayWeakness()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayWeapon",
		name = "Weapon",
		description = "Show the recommended weapon and style. A missing required item is always shown.",
		section = OVERLAY_SECTION,
		position = 15
	)
	default boolean overlayWeapon()
	{
		return true;
	}

	// ---- Account ----

	@ConfigSection(
		name = "Account",
		description = "Account type and costly training methods",
		position = 20
	)
	String ACCOUNT_SECTION = "account";

	@ConfigItem(
		keyName = "ironmanMode",
		name = "Ironman mode",
		description = "Auto follows your account type. In ironman mode a cannon and bursting/barraging are never "
			+ "suggested, whatever the two options below say.",
		section = ACCOUNT_SECTION,
		position = 20
	)
	default IronmanMode ironmanMode()
	{
		return IronmanMode.AUTO;
	}

	@ConfigItem(
		keyName = "cannon",
		name = "Use a cannon",
		description = "When you own every cannon part, prefer places where a cannon can be set up and list "
			+ "cannonballs. Ignored in ironman mode.",
		section = ACCOUNT_SECTION,
		position = 21
	)
	default boolean cannon()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bursting",
		name = "Burst or barrage",
		description = "Allow Burst and Barrage spells in the gear advice and prefer places good for them. "
			+ "Ignored in ironman mode.",
		section = ACCOUNT_SECTION,
		position = 22
	)
	default boolean bursting()
	{
		return false;
	}

	// ---- Combat assumptions ----

	@ConfigSection(
		name = "Combat assumptions",
		description = "Boosts the DPS numbers assume. Only used to compare gear; nothing here is a recommendation.",
		position = 30
	)
	String COMBAT_SECTION = "combat";

	@ConfigItem(
		keyName = "meleeBoost",
		name = "Melee potion",
		description = "Potion assumed for melee DPS.",
		section = COMBAT_SECTION,
		position = 30
	)
	default MeleeBoost meleeBoost()
	{
		return MeleeBoost.NONE;
	}

	@ConfigItem(
		keyName = "rangedBoost",
		name = "Ranged potion",
		description = "Potion assumed for ranged DPS.",
		section = COMBAT_SECTION,
		position = 31
	)
	default RangedBoost rangedBoost()
	{
		return RangedBoost.NONE;
	}

	@ConfigItem(
		keyName = "magicBoost",
		name = "Magic boost",
		description = "Potion or heart assumed for magic DPS.",
		section = COMBAT_SECTION,
		position = 32
	)
	default MagicBoost magicBoost()
	{
		return MagicBoost.NONE;
	}

	@ConfigItem(
		keyName = "meleePrayers",
		name = "Melee prayer",
		description = "Offensive prayer assumed for melee DPS.",
		section = COMBAT_SECTION,
		position = 33
	)
	default MeleePrayers meleePrayers()
	{
		return MeleePrayers.NONE;
	}

	@ConfigItem(
		keyName = "rangedPrayers",
		name = "Ranged prayer",
		description = "Offensive prayer assumed for ranged DPS.",
		section = COMBAT_SECTION,
		position = 34
	)
	default RangedPrayers rangedPrayers()
	{
		return RangedPrayers.NONE;
	}

	@ConfigItem(
		keyName = "magicPrayers",
		name = "Magic prayer",
		description = "Offensive prayer assumed for magic DPS.",
		section = COMBAT_SECTION,
		position = 35
	)
	default MagicPrayers magicPrayers()
	{
		return MagicPrayers.NONE;
	}

	// ---- Gear ----

	@ConfigSection(
		name = "Gear",
		description = "Which of your items the gear advice may use",
		position = 40
	)
	String GEAR_SECTION = "gear";

	@ConfigItem(
		keyName = "excludedItems",
		name = "Never suggest",
		description = "Item names, separated by commas, that the gear advice must not use (e.g. Abyssal tentacle, "
			+ "Toxic blowpipe). Not case-sensitive.",
		section = GEAR_SECTION,
		position = 40
	)
	default String excludedItems()
	{
		return "";
	}

	@ConfigItem(
		keyName = "useBank",
		name = "Use banked items",
		description = "Count items in your bank (as last seen) as well as what you carry and wear.",
		section = GEAR_SECTION,
		position = 41
	)
	default boolean useBank()
	{
		return true;
	}

	@Range(min = 1, max = 100_000)
	@ConfigItem(
		keyName = "minAmmo",
		name = "Minimum ammo",
		description = "Fewest arrows, bolts, darts or other ammunition you need to own for a ranged suggestion.",
		section = GEAR_SECTION,
		position = 42
	)
	default int minAmmo()
	{
		return 100;
	}

	@Range(min = 1, max = 100_000)
	@ConfigItem(
		keyName = "minCasts",
		name = "Minimum casts",
		description = "Fewest casts your runes must cover for a spell suggestion.",
		section = GEAR_SECTION,
		position = 43
	)
	default int minCasts()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "unconfirmedRequirements",
		name = "Items with unclear requirements",
		description = "Also suggest items whose wear requirements our sources disagree on or cannot check. "
			+ "You may find you cannot wear them.",
		section = GEAR_SECTION,
		position = 44
	)
	default boolean unconfirmedRequirements()
	{
		return false;
	}

	// ---- Travel ----

	@ConfigSection(
		name = "Travel",
		description = "Locations and things about your account the client cannot see",
		position = 50
	)
	String TRAVEL_SECTION = "travel";

	@ConfigItem(
		keyName = "wilderness",
		name = "Wilderness locations",
		description = "Suggest Wilderness locations. Krystilia's tasks always use them.",
		section = TRAVEL_SECTION,
		position = 50
	)
	default boolean wilderness()
	{
		return false;
	}

	/**
	 * The client cannot see the player's house, so fairy ring routes rely on this (Assumption.HOUSE_FAIRY_RING).
	 */
	@ConfigItem(
		keyName = "houseFairyRing",
		name = "House has a fairy ring",
		description = "You can teleport to your house and it has a fairy ring. Enables fairy ring routes.",
		section = TRAVEL_SECTION,
		position = 51
	)
	default boolean houseFairyRing()
	{
		return false;
	}

	@ConfigItem(
		keyName = "shortestPath",
		name = "Shortest Path button",
		description = "Shows a \"Show path\" button in the panel that asks the Shortest Path plugin (install it from the "
			+ "Plugin Hub) for a path to the nearest spot for your task.",
		section = TRAVEL_SECTION,
		position = 52
	)
	default boolean shortestPath()
	{
		return true;
	}

	@ConfigItem(
		keyName = "shortestPathAuto",
		name = "Path on new task",
		description = "Asks the Shortest Path plugin for a path as soon as you get a new task. This replaces any path "
			+ "you have set yourself.",
		section = TRAVEL_SECTION,
		position = 53
	)
	default boolean shortestPathAuto()
	{
		return false;
	}
}
