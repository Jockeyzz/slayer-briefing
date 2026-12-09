package com.slayercompanion.gear;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.requirement.RequirementStatus;
import com.slayercompanion.requirement.RequirementEvaluator;
import com.slayercompanion.requirement.RequirementContext;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.AmmoRule;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * The owned items the optimiser may use, per slot, and the owned items it may not, with reasons. Pure.
 */
final class CandidatePool
{
	/**
	 * Calc versions of items that may need charging, refilling or repair before they work (Uncharged trident, Empty
	 * blowpipe, Broken Iban's staff, Inactive blade of Saeldor, Barrows pieces degraded to 0). The wiki differs per
	 * item (an uncharged scythe still attacks, an empty blowpipe cannot be wielded, an uncharged serpentine helm cannot
	 * be equipped) and the data does not say, so they are not offered. Exempt: versions with an effect tag (only
	 * versions whose effect works are tagged, e.g. inactive Arclight), and records that working versions are
	 * canonicalised to (charged amulets of glory share the uncharged record's stats, so owning one maps to it).
	 */
	static final Set<String> NEEDS_CHARGES_VERSIONS = ImmutableSet.of("Uncharged", "Empty", "Broken", "Inactive", "0");

	/** Categories of weapons that are the projectile themselves and are counted like ammunition. */
	private static final Set<String> STACKABLE_RANGED = ImmutableSet.of("THROWN", "CHINCHOMPAS");

	private final ImmutableMap<EquipmentSlot, ImmutableList<EquipmentItem>> bySlot;
	private final ImmutableMap<Integer, AmmoRule> ammoRules;
	private final ImmutableSet<Integer> worn;
	private final ImmutableList<ExcludedItem> excluded;

	private CandidatePool(ImmutableMap<EquipmentSlot, ImmutableList<EquipmentItem>> bySlot,
		ImmutableMap<Integer, AmmoRule> ammoRules, ImmutableSet<Integer> worn, ImmutableList<ExcludedItem> excluded)
	{
		this.bySlot = bySlot;
		this.ammoRules = ammoRules;
		this.worn = worn;
		this.excluded = excluded;
	}

	/** Canonical ids that a version outside {@link #NEEDS_CHARGES_VERSIONS} maps to. */
	static ImmutableSet<Integer> rootsOfWorkingVersions(GameData data)
	{
		ImmutableSet.Builder<Integer> roots = ImmutableSet.builder();
		for (EquipmentItem item : data.items())
		{
			if (item.getCanonicalId() != item.getId()
				&& !item.getVersion().map(NEEDS_CHARGES_VERSIONS::contains).orElse(false))
			{
				roots.add(item.getCanonicalId());
			}
		}
		return roots.build();
	}

	static CandidatePool build(GameData data, GearRequest request, Set<Integer> rootsOfWorkingVersions)
	{
		OwnedItems owned = request.getOwned();
		GearOptions options = request.getOptions();
		GearConstraints constraints = request.getConstraints();
		Set<ItemStorage> storages = options.getStorages();

		// Owned ids are already canonical; the equipment lookup covers ids the data lists as variants.
		Map<Integer, EquipmentItem> items = new TreeMap<>();
		Map<Integer, Long> quantities = new LinkedHashMap<>();
		for (int id : owned.itemIds())
		{
			long quantity = owned.quantity(id, storages);
			if (quantity <= 0)
			{
				continue;
			}
			Optional<EquipmentItem> item = data.equipment(id).flatMap(i -> data.item(i.getCanonicalId()));
			if (item.isPresent())
			{
				items.putIfAbsent(item.get().getId(), item.get());
				quantities.merge(item.get().getId(), quantity, Long::sum);
			}
		}

		List<ExcludedItem> excluded = new ArrayList<>();
		Map<EquipmentSlot, List<EquipmentItem>> bySlot = new EnumMap<>(EquipmentSlot.class);
		for (EquipmentItem item : items.values())
		{
			ExcludedItem.Reason reason = null;
			String detail = "";
			if (options.getExcludedItemIds().contains(item.getId()))
			{
				reason = ExcludedItem.Reason.EXCLUDED_BY_CONFIG;
			}
			else if (constraints.getForbiddenItemIds().contains(item.getId())
				|| item.getWeaponCategory().map(constraints.getForbiddenWeaponCategories()::contains).orElse(false))
			{
				reason = ExcludedItem.Reason.FORBIDDEN;
			}
			else if (!item.getRequirements().isKnown() && !options.isIncludeUnconfirmedRequirements())
			{
				reason = ExcludedItem.Reason.UNKNOWN_REQUIREMENTS;
				detail = item.getRequirementCandidates().map(c -> "cache " + describe(c.getCache()) + " vs wiki "
					+ describe(c.getWiki())).orElse("sources conflict");
			}
			else
			{
				List<Requirement> reqs = item.getRequirements().orElse(ImmutableList.of());
				RequirementStatus status = RequirementEvaluator.all(reqs,
					RequirementContext.of(request.getProfile(), owned)).getStatus();
				if (status == RequirementStatus.UNMET)
				{
					reason = ExcludedItem.Reason.REQUIREMENTS_NOT_MET;
					detail = describe(reqs);
				}
				else if (status == RequirementStatus.UNKNOWN && !options.isIncludeUnconfirmedRequirements())
				{
					reason = ExcludedItem.Reason.UNKNOWN_REQUIREMENTS;
					detail = describe(reqs);
				}
				else if (item.getVersion().map(NEEDS_CHARGES_VERSIONS::contains).orElse(false)
					&& item.getEffects().isEmpty() && !rootsOfWorkingVersions.contains(item.getId()))
				{
					reason = ExcludedItem.Reason.NEEDS_CHARGES_OR_REPAIR;
					detail = item.getVersion().get();
				}
				else if (isCountedLikeAmmo(item) && quantities.get(item.getId()) < options.getMinAmmo()
					&& !(item.getSlot() == EquipmentSlot.WEAPON && quantities.get(item.getId()) == 1))
				{
					// A single thrown-category weapon is taken to be a non-stackable one (blowpipe, Hunter's spear).
					reason = ExcludedItem.Reason.TOO_FEW;
					detail = quantities.get(item.getId()) + " owned, fewer than " + options.getMinAmmo();
				}
			}
			if (reason != null)
			{
				excluded.add(new ExcludedItem(item.getId(), item.getName(), reason, detail));
				continue;
			}
			if (item.getSlot() == EquipmentSlot.WEAPON && item.getSpeed() < 0)
			{
				// The data marks weapons that cannot attack (greegrees) with speed -1; they hold no useful stats.
				continue;
			}
			bySlot.computeIfAbsent(item.getSlot(), s -> new ArrayList<>()).add(item);
		}

		// Bows and crossbows need a known rule and, unless they fire nothing, some compatible owned ammunition.
		Map<Integer, AmmoRule> rules = new LinkedHashMap<>();
		List<EquipmentItem> weapons = bySlot.getOrDefault(EquipmentSlot.WEAPON, new ArrayList<>());
		List<EquipmentItem> ammo = bySlot.getOrDefault(EquipmentSlot.AMMO, new ArrayList<>());
		weapons.removeIf(w ->
		{
			if (!usesAmmoRule(w))
			{
				return false;
			}
			Optional<AmmoRule> rule = data.ammoRule(w.getId());
			if (!rule.isPresent())
			{
				excluded.add(new ExcludedItem(w.getId(), w.getName(), ExcludedItem.Reason.AMMO_UNKNOWN,
					"the wiki ammunition tables do not name it"));
				return true;
			}
			if (rule.get().isFiresAmmo() && ammo.stream().noneMatch(a -> rule.get().fires(a.getId())))
			{
				excluded.add(new ExcludedItem(w.getId(), w.getName(), ExcludedItem.Reason.NO_AMMO,
					rule.get().getRule()));
				return true;
			}
			rules.put(w.getId(), rule.get());
			return false;
		});

		ImmutableMap.Builder<EquipmentSlot, ImmutableList<EquipmentItem>> frozen = ImmutableMap.builder();
		bySlot.forEach((slot, list) -> frozen.put(slot, ImmutableList.copyOf(list)));
		return new CandidatePool(frozen.build(), ImmutableMap.copyOf(rules),
			ImmutableSet.copyOf(owned.contents(ItemStorage.WORN).keySet()), ImmutableList.copyOf(excluded));
	}

	ImmutableList<EquipmentItem> slot(EquipmentSlot slot)
	{
		return bySlot.getOrDefault(slot, ImmutableList.of());
	}

	/** The ammunition rule of a candidate bow or crossbow; empty for other weapons. */
	Optional<AmmoRule> ammoRule(EquipmentItem weapon)
	{
		return Optional.ofNullable(ammoRules.get(weapon.getId()));
	}

	boolean isWorn(EquipmentItem item)
	{
		return worn.contains(item.getId());
	}

	ImmutableList<ExcludedItem> excluded()
	{
		return excluded;
	}

	static boolean usesAmmoRule(EquipmentItem weapon)
	{
		String category = weapon.getWeaponCategory().orElse("");
		return "BOW".equals(category) || "CROSSBOW".equals(category);
	}

	/** Arrows, bolts and other projectiles: ammo-slot items with any ranged bonus. */
	static boolean isProjectile(EquipmentItem item)
	{
		return item.getSlot() == EquipmentSlot.AMMO
			&& (item.getBonuses().getRangedStrength() != 0 || item.getOffence().getRanged() != 0);
	}

	private static boolean isCountedLikeAmmo(EquipmentItem item)
	{
		// Two-handed thrown weapons are the blowpipes (every one in the data): one item, never a stack. Counting
		// them like darts would hide both when two kinds share one stat record (Toxic and Blazing blowpipe).
		boolean blowpipe = item.isTwoHanded() && item.getWeaponCategory().map("THROWN"::equals).orElse(false);
		return isProjectile(item) || item.getSlot() == EquipmentSlot.WEAPON && !blowpipe
			&& item.getWeaponCategory().map(STACKABLE_RANGED::contains).orElse(false);
	}

	private static String describe(List<Requirement> reqs)
	{
		return reqs.isEmpty() ? "none stated" : reqs.toString();
	}
}
