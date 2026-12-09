package com.slayercompanion.combat;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.Supply;
import lombok.Getter;
import net.runelite.api.Skill;

/**
 * Boosting potions (and hearts) the DPS engine can assume. Boost = flat + floor(level * percent / 100), from the
 * real level, as each wiki page states. Divine versions boost the same amount as their normal potion.
 */
public enum Potion
{
	/** https://oldschool.runescape.wiki/w/Attack_potion */
	ATTACK(Supply.POTION_ATTACK, 3, 10, Skill.ATTACK),
	/** https://oldschool.runescape.wiki/w/Strength_potion */
	STRENGTH(Supply.POTION_STRENGTH, 3, 10, Skill.STRENGTH),
	/** https://oldschool.runescape.wiki/w/Super_attack */
	SUPER_ATTACK(Supply.POTION_SUPER_ATTACK, 5, 15, Skill.ATTACK),
	/** https://oldschool.runescape.wiki/w/Super_strength */
	SUPER_STRENGTH(Supply.POTION_SUPER_STRENGTH, 5, 15, Skill.STRENGTH),
	/** https://oldschool.runescape.wiki/w/Super_combat_potion (also Defence, which DPS does not use). */
	SUPER_COMBAT(Supply.POTION_SUPER_COMBAT, 5, 15, Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE),
	/** https://oldschool.runescape.wiki/w/Ranging_potion */
	RANGING(Supply.POTION_RANGING, 4, 10, Skill.RANGED),
	/** https://oldschool.runescape.wiki/w/Magic_potion ("raises the player's Magic level by 4"). */
	MAGIC(Supply.POTION_MAGIC, 4, 0, Skill.MAGIC),
	/** https://oldschool.runescape.wiki/w/Imbued_heart */
	IMBUED_HEART(Supply.IMBUED_HEART, 1, 10, Skill.MAGIC),
	/** https://oldschool.runescape.wiki/w/Saturated_heart */
	SATURATED_HEART(Supply.SATURATED_HEART, 4, 10, Skill.MAGIC);

	/** Its {@link Supply} group in task-info.json (doses, divine versions), for the "what to bring" list. */
	@Getter
	private final String supplyId;
	private final int flat;
	private final int percent;
	@Getter
	private final ImmutableSet<Skill> skills;

	Potion(String supplyId, int flat, int percent, Skill... skills)
	{
		this.supplyId = supplyId;
		this.flat = flat;
		this.percent = percent;
		this.skills = ImmutableSet.copyOf(skills);
	}

	/** The boost this potion gives to {@code skill} at real level {@code level}; 0 if it does not boost it. */
	public int boost(Skill skill, int level)
	{
		if (!skills.contains(skill))
		{
			return 0;
		}
		// Wiki: "rounded down" — floor(level * percent / 100) + flat.
		return flat + level * percent / 100;
	}
}
