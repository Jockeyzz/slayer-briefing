package com.slayercompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import org.junit.Test;

/**
 * Pins the config as players see it: sections in order, each item in its section, and the set of keys. Keys are
 * permanent once shipped, so changing this list must be a deliberate decision.
 */
public class ConfigLayoutTest
{
	private static final Map<String, List<String>> EXPECTED = new LinkedHashMap<>();

	static
	{
		EXPECTED.put("Overlay", Arrays.asList("showOverlay", "overlayLocation", "overlayRoute", "overlayAttacks",
			"overlayWeakness", "overlayWeapon"));
		EXPECTED.put("Account", Arrays.asList("ironmanMode", "cannon", "bursting"));
		EXPECTED.put("Combat assumptions", Arrays.asList("meleeBoost", "rangedBoost", "magicBoost", "meleePrayers",
			"rangedPrayers", "magicPrayers"));
		EXPECTED.put("Gear", Arrays.asList("excludedItems", "useBank", "minAmmo", "minCasts",
			"unconfirmedRequirements"));
		EXPECTED.put("Travel", Arrays.asList("wilderness", "houseFairyRing", "shortestPath", "shortestPathAuto"));
	}

	@Test
	public void sectionsAndKeysAreAsDesigned() throws Exception
	{
		Map<String, ConfigSection> sections = new LinkedHashMap<>();
		Map<String, String> sectionNameByKey = new LinkedHashMap<>();
		for (Field f : SlayerCompanionConfig.class.getFields())
		{
			ConfigSection s = f.getAnnotation(ConfigSection.class);
			if (s != null)
			{
				sections.put((String) f.get(null), s);
				sectionNameByKey.put((String) f.get(null), s.name());
			}
		}
		List<String> sectionOrder = sections.values().stream().sorted(Comparator.comparingInt(ConfigSection::position))
			.map(ConfigSection::name).collect(Collectors.toList());
		assertEquals(new ArrayList<>(EXPECTED.keySet()), sectionOrder);

		Map<String, List<ConfigItem>> items = new LinkedHashMap<>();
		for (Method m : SlayerCompanionConfig.class.getMethods())
		{
			ConfigItem item = m.getAnnotation(ConfigItem.class);
			if (item == null)
			{
				continue;
			}
			assertFalse(item.keyName() + " has no section", item.section().isEmpty());
			assertFalse(item.keyName() + " has no description", item.description().isEmpty());
			assertTrue(item.keyName() + " is in an unknown section", sectionNameByKey.containsKey(item.section()));
			items.computeIfAbsent(sectionNameByKey.get(item.section()), k -> new ArrayList<>()).add(item);
		}
		for (Map.Entry<String, List<String>> e : EXPECTED.entrySet())
		{
			List<String> keys = items.get(e.getKey()).stream().sorted(Comparator.comparingInt(ConfigItem::position))
				.map(ConfigItem::keyName).collect(Collectors.toList());
			assertEquals(e.getKey(), e.getValue(), keys);
		}
	}

	/** {@code LocationAdvisor} tells the player to enable "Wilderness locations in the config". */
	@Test
	public void wildernessOptionHasTheNameTheAdviceUses() throws Exception
	{
		ConfigItem item = SlayerCompanionConfig.class.getMethod("wilderness").getAnnotation(ConfigItem.class);
		assertEquals("Wilderness locations", item.name());
	}
}
