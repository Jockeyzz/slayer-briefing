package com.slayercompanion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.plugins.PluginDescriptor;
import org.junit.Test;

public class ScaffoldTest
{
	@Test
	public void configGroupIsPermanentName()
	{
		ConfigGroup group = SlayerCompanionConfig.class.getAnnotation(ConfigGroup.class);
		assertNotNull(group);
		assertEquals("slayercompanion", group.value());
	}

	@Test
	public void pluginIsNamedSlayerBriefing()
	{
		PluginDescriptor descriptor = SlayerCompanionPlugin.class.getAnnotation(PluginDescriptor.class);
		assertNotNull(descriptor);
		assertEquals("Slayer Briefing", descriptor.name());
	}
}
