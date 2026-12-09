package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.requirement.Requirement;
import lombok.Value;

/**
 * A SlayerArea row: Konar assigns tasks in one of these ({@code SLAYER_AREA} varp value = {@link #id}).
 */
@Value
public class KonarArea
{
	int id;
	String name;
	/** The game's phrase, e.g. "in the Catacombs of Kourend". */
	String text;
	ImmutableList<Requirement> requirements;
	String source;
}
