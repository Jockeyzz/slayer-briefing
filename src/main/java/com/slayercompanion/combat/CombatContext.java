package com.slayercompanion.combat;

import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Monster;
import com.slayercompanion.player.PlayerProfile;
import lombok.Value;
import net.runelite.api.Skill;

/**
 * Everything one DPS calculation is about, handed to each {@link DpsModifier}.
 */
@Value
public class CombatContext
{
	Loadout loadout;
	PlayerProfile profile;
	Monster monster;
	CombatAssumptions assumptions;
	CombatStyle combatStyle;
	AttackType attackType;

	/** Current (potion-boosted) level of {@code skill}. */
	public int visibleLevel(Skill skill)
	{
		int real = profile.level(skill);
		return real + assumptions.boost(skill, real);
	}
}
