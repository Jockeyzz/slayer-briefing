package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.Poison;
import lombok.Value;

/**
 * What the monster attacks with, as plain wiki facts. Deliberately has no prayer field: the plugin never recommends a
 * prayer (Jagex's third-party client guidelines, docs/research/plugin-hub-rules.md). A test keeps it that way.
 */
@Value
public class ThreatSummary
{
	String monsterName;
	/** The wiki's attack style names ("Slash", "Dragonfire", "Magical melee"); empty when the wiki states none. */
	ImmutableList<String> attackStyles;
	Poison poison;
	/** The wiki's max hit text, e.g. "21 (Melee)"; "unknown" when blank. */
	String maxHit;
}
