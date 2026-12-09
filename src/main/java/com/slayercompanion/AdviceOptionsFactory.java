package com.slayercompanion;

import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.Potion;
import com.slayercompanion.combat.Prayer;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.gear.GearOptions;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.player.PlayerProfile;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Turns the config into {@link AdviceOptions}. Pure: no client access, so every option is testable. */
public final class AdviceOptionsFactory
{
	private static final Splitter NAMES = Splitter.on(',').trimResults().omitEmptyStrings();

	private AdviceOptionsFactory()
	{
	}

	public static AdviceOptions from(SlayerCompanionConfig config, PlayerProfile profile, GameData data)
	{
		ImmutableSet<Potion> potions = ImmutableSet.<Potion>builder()
			.addAll(config.meleeBoost().getPotions())
			.addAll(config.rangedBoost().getPotions())
			.addAll(config.magicBoost().getPotions())
			.build();
		ImmutableSet<Prayer> prayers = ImmutableSet.<Prayer>builder()
			.addAll(config.meleePrayers().getPrayers())
			.addAll(config.rangedPrayers().getPrayers())
			.addAll(config.magicPrayers().getPrayers())
			.build();
		Set<ItemStorage> storages = EnumSet.allOf(ItemStorage.class);
		if (!config.useBank())
		{
			storages.remove(ItemStorage.BANK);
		}
		GearOptions gear = GearOptions.builder()
			.excludedItemIds(excludedItemIds(config.excludedItems(), data))
			.storages(ImmutableSet.copyOf(storages))
			.minAmmo(Math.max(1, config.minAmmo()))
			.minCasts(Math.max(1, config.minCasts()))
			.includeUnconfirmedRequirements(config.unconfirmedRequirements())
			.build();
		return AdviceOptions.builder()
			.ironman(config.ironmanMode().resolve(profile.getAccountType()))
			.cannon(config.cannon())
			.bursting(config.bursting())
			.allowWilderness(config.wilderness())
			.assumptions(config.houseFairyRing() ? ImmutableSet.of(Assumption.HOUSE_FAIRY_RING) : ImmutableSet.of())
			.combat(CombatAssumptions.of(potions, prayers))
			.gear(gear)
			.build();
	}

	/**
	 * Ids of every equipment record whose name matches one of the comma-separated names (case ignored), plus their
	 * stat-canonical ids, because owned items are counted under the canonical record. Unmatched names are ignored.
	 */
	static ImmutableSet<Integer> excludedItemIds(String names, GameData data)
	{
		Set<String> wanted = NAMES.splitToList(names).stream().map(n -> n.toLowerCase(Locale.ROOT))
			.collect(Collectors.toSet());
		if (wanted.isEmpty())
		{
			return ImmutableSet.of();
		}
		ImmutableSet.Builder<Integer> ids = ImmutableSet.builder();
		for (EquipmentItem item : data.items())
		{
			if (wanted.contains(item.getName().toLowerCase(Locale.ROOT)))
			{
				ids.add(item.getId());
				ids.add(item.getCanonicalId());
			}
		}
		return ids.build();
	}
}
