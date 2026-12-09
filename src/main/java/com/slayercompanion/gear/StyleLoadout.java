package com.slayercompanion.gear;

import com.google.common.collect.ImmutableMap;
import com.slayercompanion.combat.DpsResult;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.data.EquipmentSlot;
import lombok.Value;

/**
 * The best loadout found for one combat style, with its DPS and a short reason per worn item.
 */
@Value
public class StyleLoadout
{
	Loadout loadout;
	DpsResult dps;
	/** Why each worn item was chosen, e.g. "only owned item with a strength bonus". */
	ImmutableMap<EquipmentSlot, String> notes;
}
