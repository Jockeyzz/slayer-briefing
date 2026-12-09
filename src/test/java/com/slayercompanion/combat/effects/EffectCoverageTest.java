package com.slayercompanion.combat.effects;

import com.slayercompanion.data.Effect;
import com.slayercompanion.data.EquipmentItem;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static com.slayercompanion.combat.effects.EffectTestSupport.data;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * Every effect tag used in equipment.json is implemented by a modifier, handled by the core calculator, or listed in
 * combat/UNSUPPORTED.md — nothing falls through, and nothing is both implemented and listed.
 */
public class EffectCoverageTest
{
	private static final String UNSUPPORTED = "src/main/java/com/slayercompanion/combat/UNSUPPORTED.md";
	/** First-column cells of the tag table: "| `TAG` |". */
	private static final Pattern TAG_ROW = Pattern.compile("^\\| `([A-Z_]+)` \\|", Pattern.MULTILINE);

	private static Set<Effect> unsupported() throws IOException
	{
		String text = new String(Files.readAllBytes(Paths.get(UNSUPPORTED)), StandardCharsets.UTF_8);
		Set<Effect> tags = EnumSet.noneOf(Effect.class);
		Matcher m = TAG_ROW.matcher(text);
		while (m.find())
		{
			tags.add(Effect.valueOf(m.group(1)));
		}
		return tags;
	}

	@Test
	public void everyUsedTagIsImplementedOrListed() throws IOException
	{
		Set<Effect> handled = EnumSet.noneOf(Effect.class);
		handled.addAll(new EffectModifierSource().implementedTags());
		handled.addAll(EffectModifierSource.CORE_TAGS);
		handled.addAll(unsupported());
		Set<String> missing = new TreeSet<>();
		for (EquipmentItem item : data().items())
		{
			for (Effect effect : item.getEffects())
			{
				if (!handled.contains(effect))
				{
					missing.add(effect + " (" + item.getName() + ")");
				}
			}
		}
		assertEquals(new TreeSet<String>(), missing);
	}

	@Test
	public void nothingIsBothImplementedAndListed() throws IOException
	{
		Set<Effect> both = EnumSet.copyOf(new EffectModifierSource().implementedTags());
		both.retainAll(unsupported());
		assertEquals(EnumSet.noneOf(Effect.class), both);
	}

	@Test
	public void unsupportedListIsReadable() throws IOException
	{
		assertEquals(6, unsupported().size());
	}
}
