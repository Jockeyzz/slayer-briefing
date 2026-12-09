package com.slayercompanion.combat;

import com.slayercompanion.data.CombatStyle;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Offensive prayers the DPS engine can assume. These are calculation inputs chosen by the user in the config, never
 * advice: the plugin does not recommend prayers (Jagex's third-party client guidelines).
 *
 * <p>Multipliers are in percent so effective levels stay in integer arithmetic. Values: melee
 * https://oldschool.runescape.wiki/w/Maximum_melee_hit and Damage_per_second/Melee; ranged
 * https://oldschool.runescape.wiki/w/Maximum_ranged_hit and Damage_per_second/Ranged; magic accuracy
 * https://oldschool.runescape.wiki/w/Damage_per_second/Magic, magic damage https://oldschool.runescape.wiki/w/Maximum_magic_hit.
 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public enum Prayer
{
	CLARITY_OF_THOUGHT(CombatStyle.MELEE, 105, 100, 0),
	IMPROVED_REFLEXES(CombatStyle.MELEE, 110, 100, 0),
	INCREDIBLE_REFLEXES(CombatStyle.MELEE, 115, 100, 0),
	BURST_OF_STRENGTH(CombatStyle.MELEE, 100, 105, 0),
	SUPERHUMAN_STRENGTH(CombatStyle.MELEE, 100, 110, 0),
	ULTIMATE_STRENGTH(CombatStyle.MELEE, 100, 115, 0),
	CHIVALRY(CombatStyle.MELEE, 115, 118, 0),
	PIETY(CombatStyle.MELEE, 120, 123, 0),
	SHARP_EYE(CombatStyle.RANGED, 105, 105, 0),
	HAWK_EYE(CombatStyle.RANGED, 110, 110, 0),
	EAGLE_EYE(CombatStyle.RANGED, 115, 115, 0),
	DEADEYE(CombatStyle.RANGED, 118, 118, 0),
	RIGOUR(CombatStyle.RANGED, 120, 123, 0),
	MYSTIC_WILL(CombatStyle.MAGIC, 105, 100, 0),
	MYSTIC_LORE(CombatStyle.MAGIC, 110, 100, 10),
	MYSTIC_MIGHT(CombatStyle.MAGIC, 115, 100, 20),
	MYSTIC_VIGOUR(CombatStyle.MAGIC, 118, 100, 30),
	AUGURY(CombatStyle.MAGIC, 125, 100, 40);

	private final CombatStyle combatStyle;
	/** Accuracy (attack/ranged attack/magic) level multiplier, percent. */
	private final int accuracyPercent;
	/** Melee strength / ranged strength level multiplier, percent; 100 for magic prayers. */
	private final int damagePercent;
	/** Magic damage added to the additive magic damage pool, in tenths of a percent. */
	private final int magicDamagePermille;
}
