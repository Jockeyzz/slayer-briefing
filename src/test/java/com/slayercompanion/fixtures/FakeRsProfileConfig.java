package com.slayercompanion.fixtures;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.RuneScapeProfileChanged;

/**
 * A {@link ConfigManager} mock with RuneScape-profile storage that behaves like the real one for what the plugin
 * uses: values are per active profile key, reads return null while no profile is active, and a write with no
 * active profile creates one. The stored map outlives trackers, so a "client restart" is a new tracker on the
 * same instance.
 */
public final class FakeRsProfileConfig
{
	private final ConfigManager configManager = mock(ConfigManager.class);
	private final Map<String, String> values = new HashMap<>();
	private String activeProfile;
	private int writes;

	public FakeRsProfileConfig()
	{
		when(configManager.getRSProfileKey()).thenAnswer(i -> activeProfile);
		when(configManager.getRSProfileConfiguration(anyString(), anyString()))
			.thenAnswer(i -> activeProfile == null ? null
				: values.get(key(activeProfile, i.getArgument(0), i.getArgument(1))));
		doAnswer(i ->
		{
			if (activeProfile == null)
			{
				activeProfile = "rsprofile.created";
			}
			writes++;
			Object value = i.getArgument(2);
			values.put(key(activeProfile, i.getArgument(0), i.getArgument(1)), String.valueOf(value));
			return null;
		}).when(configManager).setRSProfileConfiguration(anyString(), anyString(), any());
	}

	public ConfigManager configManager()
	{
		return configManager;
	}

	/** Switches the active profile (null = none) and posts the event ConfigManager would post. */
	public void switchProfile(FakeClient fake, String profileKey)
	{
		String previous = activeProfile;
		activeProfile = profileKey;
		fake.post(new RuneScapeProfileChanged(previous, profileKey));
	}

	/** The raw stored value, or null. */
	public String stored(String profileKey, String group, String key)
	{
		return values.get(key(profileKey, group, key));
	}

	public void putRaw(String profileKey, String group, String key, String value)
	{
		values.put(key(profileKey, group, key), value);
	}

	public int writes()
	{
		return writes;
	}

	private static String key(String profile, String group, String key)
	{
		return profile + "." + group + "." + key;
	}
}
