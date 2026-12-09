package com.slayercompanion.gear;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.DpsCalculator;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.combat.effects.EffectModifierSource;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Finds the highest-DPS loadout per combat style from what the player owns and can wear, under task constraints.
 * Pure and thread-safe (no shared mutable state); meant to run on the plugin executor, never on the client thread or
 * the EDT. See {@link LoadoutSearch} for the method.
 */
public final class GearOptimizer
{
	private final GameData data;
	private final EffectModifierSource effects = new EffectModifierSource();
	private final DpsCalculator calculator;
	private final Set<Integer> rootsOfWorkingVersions;

	public GearOptimizer(GameData data)
	{
		this.data = data;
		this.calculator = new DpsCalculator(data.spells(), effects);
		this.rootsOfWorkingVersions = CandidatePool.rootsOfWorkingVersions(data);
	}

	public GearResult optimise(GearRequest request)
	{
		return optimise(request, () -> false);
	}

	/**
	 * @param cancelled polled during the search
	 * @throws CancellationException when {@code cancelled} turns true
	 */
	public GearResult optimise(GearRequest request, BooleanSupplier cancelled)
	{
		CandidatePool pool = CandidatePool.build(data, request, rootsOfWorkingVersions);
		SpellRules spells = new SpellRules(data, request);

		List<Set<Integer>> required = new ArrayList<>();
		List<RequiredItems> unmet = new ArrayList<>();
		for (RequiredItems r : request.getConstraints().getRequired())
		{
			Set<Integer> available = new HashSet<>();
			for (int id : r.getAnyOf())
			{
				data.item(id).ifPresent(item -> pool.slot(item.getSlot()).stream()
					.filter(c -> c.getId() == id).forEach(c -> available.add(id)));
			}
			if (available.isEmpty())
			{
				unmet.add(r);
			}
			else
			{
				required.add(available);
			}
		}

		LoadoutSearch search = new LoadoutSearch(data, calculator, effects, request, pool, spells, required, cancelled);
		ImmutableMap.Builder<CombatStyle, StyleLoadout> byStyle = ImmutableMap.builder();
		Optional<StyleLoadout> best = Optional.empty();
		for (CombatStyle style : CombatStyle.values())
		{
			Optional<LoadoutSearch.Found> found = search.best(style);
			if (found.isPresent())
			{
				StyleLoadout loadout = new StyleLoadout(found.get().getLoadout(), found.get().getDps(),
					notes(found.get().getLoadout(), pool, request, required));
				byStyle.put(style, loadout);
				if (!best.isPresent() || loadout.getDps().getDps() > best.get().getDps().getDps() + LoadoutSearch.EPSILON)
				{
					best = Optional.of(loadout);
				}
			}
		}
		ImmutableList.Builder<String> notes = ImmutableList.builder();
		if (spells.isSpellbookUnknown())
		{
			notes.add("Spellbook unknown: spells from every spellbook were considered.");
		}
		return new GearResult(byStyle.build(), best, pool.excluded(), ImmutableList.copyOf(unmet), notes.build());
	}

	private ImmutableMap<EquipmentSlot, String> notes(Loadout loadout, CandidatePool pool, GearRequest request,
		List<Set<Integer>> required)
	{
		Map<EquipmentSlot, String> out = new EnumMap<>(EquipmentSlot.class);
		CombatContext context = new CombatContext(loadout, request.getProfile(), request.getMonster(),
			request.getAssumptions().withOnSlayerTask(request.isOnTask()),
			loadout.getSpell().isPresent() ? CombatStyle.MAGIC : loadout.getStyle().combatStyle().get(),
			loadout.getSpell().isPresent() ? AttackType.MAGIC : loadout.getStyle().getAttackType());
		Set<Integer> requiredIds = new HashSet<>();
		required.forEach(requiredIds::addAll);
		for (Map.Entry<EquipmentSlot, EquipmentItem> e : loadout.getItems().entrySet())
		{
			out.put(e.getKey(), note(e.getValue(), context, pool, request, requiredIds));
		}
		return ImmutableMap.copyOf(out);
	}

	private String note(EquipmentItem item, CombatContext c, CandidatePool pool, GearRequest request,
		Set<Integer> requiredIds)
	{
		if (requiredIds.contains(item.getId()))
		{
			for (RequiredItems r : request.getConstraints().getRequired())
			{
				if (r.getAnyOf().contains(item.getId()))
				{
					return "Required: " + r.getReason();
				}
			}
		}
		if (request.getConstraints().getLockedSlots().containsKey(item.getSlot()))
		{
			return "Kept as set in the constraints";
		}
		if (!item.getEffects().isEmpty() && effects.anyApplies(c, effects.familyOf(item.getEffects())))
		{
			return "Special effect applies here";
		}
		if (item.getSlot() == EquipmentSlot.WEAPON)
		{
			return c.getLoadout().getSpell().isPresent() ? "Best weapon to cast " + c.getLoadout().getSpell().get()
				.getName() + " with" : "Highest DPS weapon owned for this style";
		}
		if (item.getSlot() == EquipmentSlot.AMMO && CandidatePool.isProjectile(item))
		{
			return "Best ammunition this weapon fires";
		}
		ImmutableList<EquipmentItem> candidates = pool.slot(item.getSlot());
		if (candidates.size() == 1)
		{
			return "Only owned item for this slot";
		}
		int acc = LoadoutSearch.accuracy(item, c.getCombatStyle(), c.getAttackType());
		int dmg = LoadoutSearch.damage(item, c.getCombatStyle());
		boolean bestAcc = true;
		boolean bestDmg = true;
		for (EquipmentItem other : candidates)
		{
			bestAcc &= LoadoutSearch.accuracy(other, c.getCombatStyle(), c.getAttackType()) <= acc;
			bestDmg &= LoadoutSearch.damage(other, c.getCombatStyle()) <= dmg;
		}
		String accName = accuracyName(c);
		String dmgName = damageName(c.getCombatStyle());
		if (bestAcc && bestDmg && (acc > 0 || dmg > 0))
		{
			return "Highest " + accName + " and " + dmgName + " owned";
		}
		if (bestDmg && dmg > 0)
		{
			return "Highest " + dmgName + " owned";
		}
		if (bestAcc && acc > 0)
		{
			return "Highest " + accName + " owned";
		}
		if (acc == 0 && dmg == 0)
		{
			return "No offensive bonus; chosen for defence";
		}
		return "Best combination with the other slots";
	}

	private static String accuracyName(CombatContext c)
	{
		switch (c.getCombatStyle())
		{
			case MELEE:
				return c.getAttackType().name().toLowerCase() + " bonus";
			case RANGED:
				return "ranged attack";
			default:
				return "magic attack";
		}
	}

	private static String damageName(CombatStyle style)
	{
		switch (style)
		{
			case MELEE:
				return "strength";
			case RANGED:
				return "ranged strength";
			default:
				return "magic damage";
		}
	}
}
