package com.slayercompanion.advice;

import com.slayercompanion.player.AccountType;

/** How ironman mode is decided: from the account type, or forced on or off by the player. */
public enum IronmanMode
{
	AUTO,
	ON,
	OFF;

	public boolean resolve(AccountType accountType)
	{
		switch (this)
		{
			case ON:
				return true;
			case OFF:
				return false;
			default:
				return accountType.isIronman();
		}
	}
}
