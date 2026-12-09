package com.slayercompanion.data.requirement;

import lombok.Value;

/**
 * A purchased slayer reward (a SlayerUnlock DB row).
 */
@Value
public class SlayerUnlockRequirement implements Requirement
{
	/** Row id in the cache DB table SlayerUnlock (117). */
	int unlockRow;
	/** In-game reward name, e.g. "Seeing Red". */
	String name;
	/** Cache gameval name of the row, e.g. {@code slayer_rewards_unlock_reddragons}. */
	String gameval;

	@Override
	public RequirementType getType()
	{
		return RequirementType.SLAYER_UNLOCK;
	}
}
