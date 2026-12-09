package com.slayercompanion.items;

import com.slayercompanion.SlayerCompanionConfig;
import java.util.Optional;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.ConfigManager;

/**
 * Keeps the last bank snapshot in RuneLite's RuneScape-profile config, so each account and world type (main,
 * leagues, deadman, beta) has its own copy and nothing leaves the user's RuneLite config.
 */
@Singleton
public class BankStore
{
	/** Permanent once shipped. */
	public static final String KEY = "bank";

	private final ConfigManager configManager;

	@Inject
	public BankStore(ConfigManager configManager)
	{
		this.configManager = configManager;
	}

	/** Empty when no profile is active yet, nothing was saved, or the saved value is unreadable. */
	public Optional<BankSnapshot> load()
	{
		if (configManager.getRSProfileKey() == null)
		{
			return Optional.empty();
		}
		return BankCodec.decode(configManager.getRSProfileConfiguration(SlayerCompanionConfig.GROUP, KEY));
	}

	/** Saves to the active profile; ConfigManager creates the profile if the account has none yet. */
	public void save(BankSnapshot bank)
	{
		configManager.setRSProfileConfiguration(SlayerCompanionConfig.GROUP, KEY, BankCodec.encode(bank));
	}
}
