package com.slayercompanion.combat;

import com.google.common.collect.ImmutableMap;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.WeaponStyle;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import lombok.Value;

/**
 * Worn items, the chosen weapon style and (for spellcasting) the spell. Immutable; bonuses are summed once.
 */
@Value
public class Loadout
{
	ImmutableMap<EquipmentSlot, EquipmentItem> items;
	WeaponStyle style;
	/** The spell cast (autocast or manual); empty for melee, ranged and powered staves' built-in spells. */
	Optional<Spell> spell;
	EquipmentTotals totals;

	private Loadout(ImmutableMap<EquipmentSlot, EquipmentItem> items, WeaponStyle style, Optional<Spell> spell)
	{
		this.items = items;
		this.style = style;
		this.spell = spell;
		this.totals = sum(items);
	}

	/**
	 * @throws IllegalArgumentException if an item is keyed under a slot it is not worn in
	 */
	public static Loadout of(Map<EquipmentSlot, EquipmentItem> items, WeaponStyle style, Optional<Spell> spell)
	{
		Map<EquipmentSlot, EquipmentItem> ordered = new EnumMap<>(EquipmentSlot.class);
		for (Map.Entry<EquipmentSlot, EquipmentItem> e : items.entrySet())
		{
			if (e.getValue().getSlot() != e.getKey())
			{
				throw new IllegalArgumentException(e.getValue().getName() + " is not worn in " + e.getKey());
			}
			ordered.put(e.getKey(), e.getValue());
		}
		return new Loadout(ImmutableMap.copyOf(ordered), style, spell);
	}

	public Optional<EquipmentItem> item(EquipmentSlot slot)
	{
		return Optional.ofNullable(items.get(slot));
	}

	public Optional<EquipmentItem> weapon()
	{
		return item(EquipmentSlot.WEAPON);
	}

	private static EquipmentTotals sum(Map<EquipmentSlot, EquipmentItem> items)
	{
		int stab = 0;
		int slash = 0;
		int crush = 0;
		int magic = 0;
		int ranged = 0;
		int strength = 0;
		int rangedStrength = 0;
		int magicDamagePermille = 0;
		int prayer = 0;
		for (EquipmentItem item : items.values())
		{
			EquipmentItem.AttackBonuses o = item.getOffence();
			stab += o.getStab();
			slash += o.getSlash();
			crush += o.getCrush();
			magic += o.getMagic();
			ranged += o.getRanged();
			EquipmentItem.OtherBonuses b = item.getBonuses();
			strength += b.getStrength();
			rangedStrength += b.getRangedStrength();
			magicDamagePermille += (int) Math.round(b.getMagicDamage() * 10);
			prayer += b.getPrayer();
		}
		return new EquipmentTotals(stab, slash, crush, magic, ranged, strength, rangedStrength, magicDamagePermille,
			prayer);
	}
}
