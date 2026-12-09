package com.slayercompanion.fixtures;

import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import lombok.Value;

/**
 * A player archetype fixture ({@code src/test/resources/profiles/*.json}, see TESTING.md).
 */
@Value
public class Archetype
{
	String name;
	String description;
	PlayerProfile profile;
	OwnedItems items;
}
