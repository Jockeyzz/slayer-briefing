package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import java.util.Optional;
import lombok.Value;
import net.runelite.api.Skill;

/**
 * One selectable attack style of a weapon category.
 */
@Value
public class WeaponStyle
{
	String name;
	AttackType attackType;
	/** Present for ranged styles whose defence group the module states. */
	Optional<RangedType> rangedType;
	Stance stance;
	ImmutableList<Skill> experience;
	/** Invisible level boosts of the stance, e.g. {ATTACK: 3} for accurate melee. */
	ImmutableMap<Skill, Integer> boost;
	String boostRaw;
	Optional<String> description;

	/** The combat class this style attacks with; empty for styles that do not attack. */
	public Optional<CombatStyle> combatStyle()
	{
		switch (attackType)
		{
			case STAB:
			case SLASH:
			case CRUSH:
				return Optional.of(CombatStyle.MELEE);
			case RANGED:
				return Optional.of(CombatStyle.RANGED);
			case MAGIC:
				return Optional.of(CombatStyle.MAGIC);
			default:
				return Optional.empty();
		}
	}
}
