package com.slayercompanion;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/**
 * Dev-client launcher used by {@code ./gradlew run}; not a unit test.
 */
public class SlayerCompanionPluginTest
{
	// loadBuiltin is a generic varargs method; the single-class call is type-safe.
	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(SlayerCompanionPlugin.class);
		RuneLite.main(args);
	}
}
