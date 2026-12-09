package com.slayercompanion.gear;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementContext;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.RuneSupplyData;
import com.slayercompanion.data.Spell;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * Which spells the player can cast: spellbook, Magic and Slayer level, spell requirements, a required weapon, and
 * runes for {@link GearOptions#getMinCasts()} casts counting combination runes and rune-providing worn items.
 */
final class SpellRules
{
	private final RuneSupplyData runeData;
	private final OwnedItems owned;
	private final Set<ItemStorage> storages;
	private final int minCasts;
	/** Spells passing every check that does not depend on the worn weapon and shield. */
	private final ImmutableList<Spell> candidates;
	private final boolean spellbookUnknown;

	SpellRules(GameData data, GearRequest request)
	{
		this.runeData = data.runeSupply();
		this.owned = request.getOwned();
		this.storages = request.getOptions().getStorages();
		this.minCasts = request.getOptions().getMinCasts();
		PlayerProfile profile = request.getProfile();
		this.spellbookUnknown = !profile.getSpellbook().isPresent();
		List<Spell> out = new ArrayList<>();
		for (Spell spell : data.spells())
		{
			if (spell.isMultiTarget() && !request.getOptions().isAllowMultiTargetSpells())
			{
				continue;
			}
			if (profile.getSpellbook().isPresent() && profile.getSpellbook().get() != spell.getSpellbook())
			{
				continue;
			}
			if (profile.level(Skill.MAGIC) < spell.getMagicLevel()
				|| spell.getSlayerLevel().isPresent() && profile.level(Skill.SLAYER) < spell.getSlayerLevel().getAsInt())
			{
				continue;
			}
			if (!RequirementEvaluator.all(spell.getRequirements(), RequirementContext.of(profile, owned)).isMet())
			{
				continue;
			}
			out.add(spell);
		}
		this.candidates = ImmutableList.copyOf(out);
	}

	ImmutableList<Spell> candidates()
	{
		return candidates;
	}

	/** True when the spellbook could not be read and spells from every spellbook were considered. */
	boolean isSpellbookUnknown()
	{
		return spellbookUnknown;
	}

	/** Rune ids the item provides without limit (staves, Kodai wand, charged tomes). */
	ImmutableSet<Integer> providedBy(EquipmentItem item)
	{
		return runeData.providedBy(item.getId());
	}

	/**
	 * @param weapon empty when unarmed
	 * @param shield empty when no shield is worn
	 */
	boolean castable(Spell spell, Optional<EquipmentItem> weapon, Optional<EquipmentItem> shield)
	{
		if (!spell.getRequiredWeaponIds().isEmpty() && !(weapon.isPresent()
			&& (spell.getRequiredWeaponIds().contains(weapon.get().getId())
			|| spell.getRequiredWeaponIds().contains(weapon.get().getCanonicalId()))))
		{
			return false;
		}
		Set<Integer> free = new HashSet<>();
		weapon.ifPresent(w -> free.addAll(providedBy(w)));
		shield.ifPresent(s -> free.addAll(providedBy(s)));
		for (Spell.RuneCost cost : spell.getRunes())
		{
			if (!free.contains(cost.getItemId())
				&& available(cost.getItemId()) < (long) cost.getQuantity() * minCasts)
			{
				return false;
			}
		}
		return true;
	}

	/** Whether the item provides a rune the spell needs. */
	boolean helpsCast(EquipmentItem item, Spell spell)
	{
		ImmutableSet<Integer> provided = providedBy(item);
		return !provided.isEmpty() && spell.getRunes().stream().anyMatch(c -> provided.contains(c.getItemId()));
	}

	/** Owned runes of this kind, counting combination runes (each counts as one of each of its runes). */
	private long available(int runeId)
	{
		long total = owned.quantity(runeId, storages);
		for (Map.Entry<Integer, ImmutableSet<Integer>> combo : runeData.getCombinationRunes().entrySet())
		{
			if (combo.getValue().contains(runeId))
			{
				total += owned.quantity(combo.getKey(), storages);
			}
		}
		return total;
	}
}
