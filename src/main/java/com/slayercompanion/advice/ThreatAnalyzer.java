package com.slayercompanion.advice;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.Monster;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Builds a {@link ThreatSummary} from the monster's wiki facts, unchanged except for notes about prayer. */
public final class ThreatAnalyzer
{
	static final String UNKNOWN = "unknown";

	/**
	 * A parenthetical about prayer in a wiki attack style, e.g. "Magic (100% prayer penetration)" on the Kraken
	 * and the Thermonuclear smoke devil. It tells the player how prayer works against that attack, which Jagex's
	 * third-party client guidelines do not allow (docs/research/plugin-hub-rules.md); the style itself stays.
	 */
	private static final Pattern PRAYER_NOTE = Pattern.compile("\\s*\\([^)]*\\b(pray|protect)[^)]*\\)",
		Pattern.CASE_INSENSITIVE);

	private ThreatAnalyzer()
	{
	}

	/**
	 * Drops max-hit values that are about a prayer (Verac: "15 (Protect from Melee)" is his hit through it): the value
	 * would tell the player which prayer applies. Falls back to unknown if nothing else is left.
	 */
	static String withoutPrayerValues(String maxHit)
	{
		String kept = Arrays.stream(maxHit.split(",\\s*"))
			.filter(v -> !PRAYER_NOTE.matcher(v).find())
			.collect(Collectors.joining(", "));
		return kept.isEmpty() ? UNKNOWN : kept;
	}

	public static ThreatSummary analyze(Monster monster)
	{
		ImmutableList.Builder<String> styles = ImmutableList.builder();
		for (String raw : monster.getAttackStylesRaw())
		{
			String s = PRAYER_NOTE.matcher(raw).replaceAll("").trim();
			// The wiki uses "N/A" / "None" for monsters that do not attack; those are not attack styles.
			if (!s.isEmpty() && !s.equalsIgnoreCase("N/A") && !s.equalsIgnoreCase("None"))
			{
				styles.add(s);
			}
		}
		String maxHit = monster.getMaxHitRaw() == null || monster.getMaxHitRaw().trim().isEmpty() ? UNKNOWN
			: withoutPrayerValues(monster.getMaxHitRaw().trim());
		return new ThreatSummary(monster.getName(), styles.build(), monster.getPoison(), maxHit);
	}
}
