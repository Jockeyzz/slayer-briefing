package com.slayercompanion.gear;

import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.DpsCalculator;
import com.slayercompanion.combat.DpsResult;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.combat.effects.DamageRules;
import com.slayercompanion.combat.effects.EffectModifierSource;
import com.slayercompanion.data.AmmoRule;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.WeaponCategory;
import com.slayercompanion.data.WeaponStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Exhaustive reference: every combination of candidate items (or nothing) in every slot, every weapon style and
 * every castable spell. Shares only the candidate filter and spell rules with the optimiser, not its search.
 */
final class BruteForce
{
	private final GameData data;
	private final GearRequest request;
	private final CandidatePool pool;
	private final SpellRules spells;
	private final DpsCalculator calculator;
	private final CombatAssumptions assumptions;
	private final List<Set<Integer>> required;
	long evaluations;

	BruteForce(GameData data, GearRequest request, List<Set<Integer>> required)
	{
		this.data = data;
		this.request = request;
		this.pool = CandidatePool.build(data, request, CandidatePool.rootsOfWorkingVersions(data));
		this.spells = new SpellRules(data, request);
		this.calculator = new DpsCalculator(data.spells(), new EffectModifierSource());
		this.assumptions = request.getAssumptions().withOnSlayerTask(request.isOnTask());
		this.required = required;
	}

	/** Best DPS per style; absent styles have no valid loadout. */
	Map<CombatStyle, Double> best()
	{
		Map<CombatStyle, Double> best = new EnumMap<>(CombatStyle.class);
		List<Optional<EquipmentItem>> weapons = new ArrayList<>();
		pool.slot(EquipmentSlot.WEAPON).forEach(w -> weapons.add(Optional.of(w)));
		weapons.add(Optional.empty());
		for (Optional<EquipmentItem> weapon : weapons)
		{
			Optional<WeaponCategory> category = weapon.isPresent()
				? weapon.get().getWeaponCategory().flatMap(data::weaponCategory) : data.weaponCategory("UNARMED");
			if (category.isPresent())
			{
				for (WeaponStyle style : category.get().getStyles())
				{
					if (style.combatStyle().isPresent())
					{
						run(weapon, style, Optional.empty(), best);
					}
				}
			}
			WeaponStyle any = category.orElseGet(() -> data.weaponCategory("UNARMED").get()).getStyles().get(0);
			for (Spell spell : spells.candidates())
			{
				run(weapon, any, Optional.of(spell), best);
			}
		}
		return best;
	}

	private void run(Optional<EquipmentItem> weapon, WeaponStyle style, Optional<Spell> spell,
		Map<CombatStyle, Double> best)
	{
		CombatStyle cs = spell.isPresent() ? CombatStyle.MAGIC : style.combatStyle().get();
		Optional<AmmoRule> rule = weapon.flatMap(pool::ammoRule);
		boolean firesAmmo = cs == CombatStyle.RANGED && rule.map(AmmoRule::isFiresAmmo).orElse(false);
		List<EquipmentSlot> slots = new ArrayList<>();
		List<List<EquipmentItem>> options = new ArrayList<>();
		for (EquipmentSlot slot : EquipmentSlot.values())
		{
			if (slot == EquipmentSlot.WEAPON || slot == EquipmentSlot.SHIELD && weapon.map(EquipmentItem::isTwoHanded)
				.orElse(false))
			{
				continue;
			}
			List<EquipmentItem> o = new ArrayList<>();
			Integer locked = request.getConstraints().getLockedSlots().get(slot);
			boolean mustFill = locked != null || slot == EquipmentSlot.AMMO && firesAmmo;
			if (!mustFill)
			{
				o.add(null);
			}
			for (EquipmentItem item : pool.slot(slot))
			{
				if (locked != null && locked != item.getId())
				{
					continue;
				}
				if (slot == EquipmentSlot.AMMO && (firesAmmo ? !rule.get().fires(item.getId())
					: CandidatePool.isProjectile(item)))
				{
					continue;
				}
				o.add(item);
			}
			if (o.isEmpty())
			{
				return;
			}
			slots.add(slot);
			options.add(o);
		}
		Map<EquipmentSlot, EquipmentItem> chosen = new EnumMap<>(EquipmentSlot.class);
		weapon.ifPresent(w -> chosen.put(EquipmentSlot.WEAPON, w));
		recurse(0, slots, options, chosen, weapon, style, spell, cs, best);
	}

	private void recurse(int i, List<EquipmentSlot> slots, List<List<EquipmentItem>> options,
		Map<EquipmentSlot, EquipmentItem> chosen, Optional<EquipmentItem> weapon, WeaponStyle style,
		Optional<Spell> spell, CombatStyle cs, Map<CombatStyle, Double> best)
	{
		if (i < slots.size())
		{
			for (EquipmentItem item : options.get(i))
			{
				if (item == null)
				{
					chosen.remove(slots.get(i));
				}
				else
				{
					chosen.put(slots.get(i), item);
				}
				recurse(i + 1, slots, options, chosen, weapon, style, spell, cs, best);
			}
			chosen.remove(slots.get(i));
			return;
		}
		for (Set<Integer> anyOf : required)
		{
			if (chosen.values().stream().noneMatch(item -> anyOf.contains(item.getId())))
			{
				return;
			}
		}
		if (spell.isPresent() && !spells.castable(spell.get(), weapon,
			Optional.ofNullable(chosen.get(EquipmentSlot.SHIELD))))
		{
			return;
		}
		Loadout loadout = Loadout.of(chosen, style, spell);
		if (!DamageRules.canDamage(loadout, request.getMonster()))
		{
			return;
		}
		evaluations++;
		DpsResult r = calculator.calculate(loadout, request.getProfile(), request.getMonster(), assumptions);
		if (r.isSupported() && r.getDps() > 0)
		{
			best.merge(cs, r.getDps(), Math::max);
		}
	}
}
