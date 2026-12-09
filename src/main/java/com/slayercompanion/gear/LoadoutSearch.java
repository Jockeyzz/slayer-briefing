package com.slayercompanion.gear;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.DpsCalculator;
import com.slayercompanion.combat.DpsResult;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.combat.effects.DamageRules;
import com.slayercompanion.combat.effects.EffectModifierSource;
import com.slayercompanion.data.AmmoRule;
import com.slayercompanion.data.AttackStyle;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.WeaponCategory;
import com.slayercompanion.data.WeaponStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import lombok.Value;

/**
 * Exact search for the highest-DPS loadout of one combat style.
 *
 * <p>For a fixed weapon, weapon style and spell, the DPS depends on the other slots only through (a) the sum of two
 * bonuses (accuracy and damage of that style: e.g. slash attack and strength) and (b) effect tags. With the effects
 * fixed, DPS never decreases when either sum grows (accuracy and max hit are non-decreasing in them; every effect
 * multiplies and floors non-decreasing values). So:
 * <ul>
 * <li>items whose effects can matter here, items a constraint requires, fired ammunition and rune-providing shields
 * are <em>explicit</em> choices, enumerated in every combination (with "something plain" as the alternative);</li>
 * <li>all other items are <em>plain</em>: only their two sums matter, so per slot and then across slots only the
 * Pareto front of (accuracy, damage, tie-break) can hold the optimum;</li>
 * <li>every explicit combination is evaluated with the real calculator against every point of the plain front.</li>
 * </ul>
 * Brute force on small inventories confirms the result ({@code GearBruteForceTest}).
 */
final class LoadoutSearch
{
	/** DPS values closer than this are equal and go to the tie-break. */
	static final double EPSILON = 1e-9;
	private static final int MAX_RELEVANCE_COMBOS = 64;
	private static final EquipmentSlot[] OTHER_SLOTS;

	static
	{
		List<EquipmentSlot> slots = new ArrayList<>();
		for (EquipmentSlot s : EquipmentSlot.values())
		{
			if (s != EquipmentSlot.WEAPON)
			{
				slots.add(s);
			}
		}
		OTHER_SLOTS = slots.toArray(new EquipmentSlot[0]);
	}

	private final GameData data;
	private final DpsCalculator calculator;
	private final EffectModifierSource effects;
	private final GearRequest request;
	private final CandidatePool pool;
	private final SpellRules spells;
	private final CombatAssumptions assumptions;
	private final BooleanSupplier cancelled;
	/** Required-item sets the player can satisfy; each must be met by an explicit choice. */
	private final List<Set<Integer>> required;
	private final Set<Integer> requiredIds;
	private final Map<EquipmentSlot, Integer> locked;
	private final Map<String, Boolean> relevanceCache = new HashMap<>();
	private long evaluations;

	LoadoutSearch(GameData data, DpsCalculator calculator, EffectModifierSource effects, GearRequest request,
		CandidatePool pool, SpellRules spells, List<Set<Integer>> required, BooleanSupplier cancelled)
	{
		this.data = data;
		this.calculator = calculator;
		this.effects = effects;
		this.request = request;
		this.pool = pool;
		this.spells = spells;
		this.assumptions = request.getAssumptions().withOnSlayerTask(request.isOnTask());
		this.cancelled = cancelled;
		this.required = required;
		Set<Integer> ids = new HashSet<>();
		required.forEach(ids::addAll);
		this.requiredIds = ids;
		this.locked = request.getConstraints().getLockedSlots();
	}

	long evaluations()
	{
		return evaluations;
	}

	/** The best loadout for {@code style}, if the player can damage the monster with it at all. */
	Optional<Found> best(CombatStyle style)
	{
		Best best = new Best();
		List<WeaponChoice> pairs = new ArrayList<>();
		for (Optional<EquipmentItem> weapon : weapons())
		{
			Optional<WeaponCategory> category = category(weapon);
			if (!category.isPresent())
			{
				continue;
			}
			for (WeaponStyle ws : category.get().getStyles())
			{
				if (ws.combatStyle().orElse(null) == style)
				{
					pairs.add(new WeaponChoice(weapon, ws));
				}
			}
		}
		for (WeaponChoice pair : undominated(pairs, style))
		{
			checkCancelled();
			searchFixed(pair.weapon, pair.style, Optional.empty(), best);
		}
		if (style == CombatStyle.MAGIC)
		{
			for (Spell spell : spells.candidates())
			{
				for (Optional<EquipmentItem> weapon : spellWeapons(spell))
				{
					checkCancelled();
					searchFixed(weapon, spellStyle(weapon), Optional.of(spell), best);
				}
			}
		}
		return Optional.ofNullable(best.found);
	}

	// ---- weapons

	private List<Optional<EquipmentItem>> weapons()
	{
		List<Optional<EquipmentItem>> out = new ArrayList<>();
		Integer lockedWeapon = locked.get(EquipmentSlot.WEAPON);
		for (EquipmentItem w : pool.slot(EquipmentSlot.WEAPON))
		{
			if (lockedWeapon == null || lockedWeapon == w.getId())
			{
				out.add(Optional.of(w));
			}
		}
		if (lockedWeapon == null)
		{
			out.add(Optional.empty());
		}
		return out;
	}

	/**
	 * Drops (weapon, style) pairs that another owned pair beats outright, so a large bank does not search hundreds of
	 * plain weapons. A pair is beaten when the other has the same attack type, stance, style boost, speed, hands and
	 * ammunition, and is no lower in both the style's attack bonus and its strength bonus. Such a pair can never give
	 * more DPS. Weapons with effects, required or locked weapons, and unarmed are always kept. Weapons of different
	 * categories compete when their styles match.
	 */
	private List<WeaponChoice> undominated(List<WeaponChoice> pairs, CombatStyle style)
	{
		Map<List<Object>, List<Point>> groups = new LinkedHashMap<>();
		Map<EquipmentItem, List<WeaponChoice>> byItemAndKey = new HashMap<>();
		List<WeaponChoice> out = new ArrayList<>();
		for (WeaponChoice pair : pairs)
		{
			Optional<EquipmentItem> weapon = pair.weapon;
			if (!weapon.isPresent() || !weapon.get().getEffects().isEmpty() || requiredIds.contains(weapon.get().getId())
				|| locked.containsKey(EquipmentSlot.WEAPON))
			{
				out.add(pair);
				continue;
			}
			EquipmentItem w = weapon.get();
			WeaponStyle ws = pair.style;
			List<Object> key = Arrays.asList(ws.getAttackType(), ws.getStance(), ws.getRangedType(), ws.getBoostRaw(),
				w.getSpeed(), w.isTwoHanded(), pool.ammoRule(w));
			groups.computeIfAbsent(key, k -> new ArrayList<>()).add(point(w, style, ws.getAttackType()));
			byItemAndKey.computeIfAbsent(w, k -> new ArrayList<>()).add(pair);
		}
		for (Map.Entry<List<Object>, List<Point>> group : groups.entrySet())
		{
			for (Point p : pareto(group.getValue()))
			{
				for (WeaponChoice pair : byItemAndKey.get(p.item))
				{
					if (Arrays.asList(pair.style.getAttackType(), pair.style.getStance(), pair.style.getRangedType(),
						pair.style.getBoostRaw(), p.item.getSpeed(), p.item.isTwoHanded(), pool.ammoRule(p.item))
						.equals(group.getKey()))
					{
						out.add(pair);
					}
				}
			}
		}
		return out;
	}

	/** One weapon (or none) with one of its styles. */
	private static final class WeaponChoice
	{
		final Optional<EquipmentItem> weapon;
		final WeaponStyle style;

		WeaponChoice(Optional<EquipmentItem> weapon, WeaponStyle style)
		{
			this.weapon = weapon;
			this.style = style;
		}
	}

	private Optional<WeaponCategory> category(Optional<EquipmentItem> weapon)
	{
		if (!weapon.isPresent())
		{
			return data.weaponCategory("UNARMED");
		}
		return weapon.get().getWeaponCategory().flatMap(data::weaponCategory);
	}

	/** Casting ignores the weapon style (style bonus 0); any style of the weapon serves as the loadout's style. */
	private WeaponStyle spellStyle(Optional<EquipmentItem> weapon)
	{
		return category(weapon).orElseGet(() -> data.weaponCategory("UNARMED").get()).getStyles().get(0);
	}

	/**
	 * Weapons worth trying with a spell: those that matter beyond their magic bonuses (effects, runes, the spell's
	 * required weapon, a constraint) and the Pareto front of the rest, separately for one- and two-handed weapons.
	 */
	private List<Optional<EquipmentItem>> spellWeapons(Spell spell)
	{
		List<Optional<EquipmentItem>> special = new ArrayList<>();
		List<Point> oneHanded = new ArrayList<>();
		List<Point> twoHanded = new ArrayList<>();
		for (Optional<EquipmentItem> weapon : weapons())
		{
			if (!spells.castable(spell, weapon, Optional.empty()) && !castableWithSomeShield(spell, weapon))
			{
				continue;
			}
			if (!weapon.isPresent())
			{
				oneHanded.add(new Point(0, 0, 0, null));
				continue;
			}
			EquipmentItem w = weapon.get();
			boolean matters = requiredIds.contains(w.getId()) || locked.containsKey(EquipmentSlot.WEAPON)
				|| spells.helpsCast(w, spell) || !spell.getRequiredWeaponIds().isEmpty()
				|| !w.getEffects().isEmpty() && weaponEffectRelevant(w, spell);
			if (matters)
			{
				special.add(weapon);
			}
			else
			{
				Point p = point(w, CombatStyle.MAGIC, AttackType.MAGIC);
				(w.isTwoHanded() ? twoHanded : oneHanded).add(p);
			}
		}
		List<Optional<EquipmentItem>> out = new ArrayList<>(special);
		for (Point p : pareto(oneHanded))
		{
			out.add(Optional.ofNullable(p.item));
		}
		for (Point p : pareto(twoHanded))
		{
			out.add(Optional.of(p.item));
		}
		return out;
	}

	private boolean castableWithSomeShield(Spell spell, Optional<EquipmentItem> weapon)
	{
		for (EquipmentItem shield : pool.slot(EquipmentSlot.SHIELD))
		{
			if (spells.helpsCast(shield, spell) && spells.castable(spell, weapon, Optional.of(shield)))
			{
				return true;
			}
		}
		return false;
	}

	private boolean weaponEffectRelevant(EquipmentItem weapon, Spell spell)
	{
		Loadout alone = Loadout.of(Collections.singletonMap(EquipmentSlot.WEAPON, weapon),
			spellStyle(Optional.of(weapon)), Optional.of(spell));
		CombatContext c = new CombatContext(alone, request.getProfile(), request.getMonster(), assumptions,
			CombatStyle.MAGIC, AttackType.MAGIC);
		return effects.anyApplies(c, effects.familyOf(weapon.getEffects()));
	}

	// ---- one weapon, style and spell

	private void searchFixed(Optional<EquipmentItem> weapon, WeaponStyle style, Optional<Spell> spell, Best best)
	{
		CombatStyle cs = spell.isPresent() ? CombatStyle.MAGIC : style.combatStyle().get();
		AttackType at = spell.isPresent() ? AttackType.MAGIC : style.getAttackType();
		boolean twoHanded = weapon.map(EquipmentItem::isTwoHanded).orElse(false);
		Optional<AmmoRule> ammoRule = weapon.flatMap(pool::ammoRule);
		boolean firesAmmo = cs == CombatStyle.RANGED && ammoRule.map(AmmoRule::isFiresAmmo).orElse(false);

		List<EquipmentSlot> explicitSlots = new ArrayList<>();
		List<List<Choice>> explicitChoices = new ArrayList<>();
		Map<EquipmentSlot, List<Point>> plainFronts = new EnumMap<>(EquipmentSlot.class);
		for (EquipmentSlot slot : OTHER_SLOTS)
		{
			if (slot == EquipmentSlot.SHIELD && twoHanded)
			{
				if (locked.containsKey(EquipmentSlot.SHIELD))
				{
					return;
				}
				continue;
			}
			List<EquipmentItem> candidates = new ArrayList<>();
			for (EquipmentItem item : pool.slot(slot))
			{
				Integer lockedId = locked.get(slot);
				if (lockedId != null && lockedId != item.getId())
				{
					continue;
				}
				if (slot == EquipmentSlot.AMMO && (firesAmmo ? !ammoRule.get().fires(item.getId())
					: CandidatePool.isProjectile(item)))
				{
					continue;
				}
				candidates.add(item);
			}
			boolean mustFill = locked.containsKey(slot) || slot == EquipmentSlot.AMMO && firesAmmo;
			if (mustFill && candidates.isEmpty())
			{
				return;
			}
			List<Choice> explicit = new ArrayList<>();
			List<Point> plain = new ArrayList<>();
			if (!mustFill)
			{
				plain.add(new Point(0, 0, 0, null));
			}
			for (EquipmentItem item : candidates)
			{
				if (mustFill || isExplicit(item, weapon, style, spell, cs, at))
				{
					explicit.add(new Choice(item));
				}
				else
				{
					plain.add(point(item, cs, at));
				}
			}
			if (slot == EquipmentSlot.AMMO && firesAmmo)
			{
				explicit = pruneAmmo(explicit, weapon, style, spell, cs, at);
			}
			else
			{
				explicit = pruneSameEffects(explicit, spell, cs, at);
			}
			if (!explicit.isEmpty())
			{
				if (!mustFill)
				{
					explicit.add(Choice.PLAIN);
				}
				explicitSlots.add(slot);
				explicitChoices.add(explicit);
			}
			if (!mustFill)
			{
				plainFronts.put(slot, pareto(plain));
			}
		}

		Choice[] chosen = new Choice[explicitSlots.size()];
		Map<Integer, List<Point>> frontsByMask = new HashMap<>();
		enumerate(0, chosen, explicitSlots, explicitChoices, plainFronts, frontsByMask, weapon, style, spell, cs, at,
			best);
	}

	/**
	 * Of explicit items with exactly the same effect tags, keeps those not beaten in (accuracy, damage, worn). The
	 * same tags give the same modifiers, and DPS does not drop as the bonuses grow. Without this, every such item in
	 * a large bank would multiply the loadouts tried. Required, locked and rune-giving items always stay.
	 */
	private List<Choice> pruneSameEffects(List<Choice> explicit, Optional<Spell> spell, CombatStyle cs, AttackType at)
	{
		Map<Set<Effect>, List<Point>> groups = new LinkedHashMap<>();
		List<Choice> out = new ArrayList<>();
		for (Choice c : explicit)
		{
			EquipmentItem item = c.item;
			if (requiredIds.contains(item.getId()) || locked.containsKey(item.getSlot())
				|| spell.isPresent() && spells.helpsCast(item, spell.get()))
			{
				out.add(c);
				continue;
			}
			groups.computeIfAbsent(ImmutableSet.copyOf(item.getEffects()), k -> new ArrayList<>())
				.add(point(item, cs, at));
		}
		for (List<Point> group : groups.values())
		{
			for (Point p : pareto(group))
			{
				out.add(new Choice(p.item));
			}
		}
		return out;
	}

	private void enumerate(int index, Choice[] chosen, List<EquipmentSlot> slots, List<List<Choice>> choices,
		Map<EquipmentSlot, List<Point>> plainFronts, Map<Integer, List<Point>> frontsByMask,
		Optional<EquipmentItem> weapon, WeaponStyle style, Optional<Spell> spell, CombatStyle cs, AttackType at,
		Best best)
	{
		if (index < slots.size())
		{
			for (Choice c : choices.get(index))
			{
				chosen[index] = c;
				enumerate(index + 1, chosen, slots, choices, plainFronts, frontsByMask, weapon, style, spell, cs, at,
					best);
			}
			return;
		}
		Map<EquipmentSlot, EquipmentItem> base = new EnumMap<>(EquipmentSlot.class);
		weapon.ifPresent(w -> base.put(EquipmentSlot.WEAPON, w));
		int plainMask = 0;
		for (int i = 0; i < slots.size(); i++)
		{
			if (chosen[i].item != null)
			{
				base.put(slots.get(i), chosen[i].item);
			}
		}
		for (Map.Entry<EquipmentSlot, List<Point>> e : plainFronts.entrySet())
		{
			if (!base.containsKey(e.getKey()))
			{
				plainMask |= 1 << e.getKey().ordinal();
			}
		}
		if (!requiredSatisfied(base))
		{
			return;
		}
		if (spell.isPresent() && !spells.castable(spell.get(), weapon,
			Optional.ofNullable(base.get(EquipmentSlot.SHIELD))))
		{
			return;
		}
		final int mask = plainMask;
		List<Point> front = frontsByMask.computeIfAbsent(mask, m -> combinedFront(plainFronts, m));
		for (Point p : front)
		{
			Map<EquipmentSlot, EquipmentItem> items = new EnumMap<>(base);
			for (Point q = p; q != null; q = q.previous)
			{
				if (q.item != null)
				{
					items.put(q.item.getSlot(), q.item);
				}
			}
			evaluate(items, style, spell, best);
		}
	}

	private void evaluate(Map<EquipmentSlot, EquipmentItem> items, WeaponStyle style, Optional<Spell> spell, Best best)
	{
		if ((++evaluations & 0x3FF) == 0)
		{
			checkCancelled();
		}
		Loadout loadout = Loadout.of(items, style, spell);
		if (!DamageRules.canDamage(loadout, request.getMonster()))
		{
			return;
		}
		DpsResult result = calculator.calculate(loadout, request.getProfile(), request.getMonster(), assumptions);
		// A loadout whose every hit is 0 (flat armour above the max hit, e.g. a drake's 2 against a max hit of 1)
		// cannot kill the monster; offering it would hide the "nothing you own can damage it" warning.
		if (!result.isSupported() || result.getDps() <= 0)
		{
			return;
		}
		double tie = 0;
		for (EquipmentItem item : items.values())
		{
			tie += tieScore(item);
		}
		best.offer(new Found(loadout, result, tie));
	}

	// ---- classification

	private boolean isExplicit(EquipmentItem item, Optional<EquipmentItem> weapon, WeaponStyle style,
		Optional<Spell> spell, CombatStyle cs, AttackType at)
	{
		if (requiredIds.contains(item.getId()) || locked.containsKey(item.getSlot()))
		{
			return true;
		}
		if (spell.isPresent() && item.getSlot() == EquipmentSlot.SHIELD && spells.helpsCast(item, spell.get()))
		{
			return true;
		}
		return !item.getEffects().isEmpty() && relevant(item, weapon, style, spell, cs, at);
	}

	/**
	 * Whether an effect of the item can change the DPS with this weapon, style and spell: some modifier of its effect
	 * family applies when it is worn together with any combination of the owned items of the same family (set
	 * effects need the other pieces). Over-approximating only costs time; under-approximating would lose loadouts,
	 * so an oversized family counts as relevant.
	 */
	private boolean relevant(EquipmentItem item, Optional<EquipmentItem> weapon, WeaponStyle style,
		Optional<Spell> spell, CombatStyle cs, AttackType at)
	{
		String key = item.getId() + "/" + weapon.map(EquipmentItem::getId).orElse(-1) + "/" + style.getName() + "/"
			+ spell.map(Spell::getName).orElse("");
		Boolean cached = relevanceCache.get(key);
		if (cached != null)
		{
			return cached;
		}
		Set<Effect> family = effects.familyOf(item.getEffects());
		List<EquipmentSlot> slots = new ArrayList<>();
		List<List<EquipmentItem>> members = new ArrayList<>();
		int combos = 1;
		for (EquipmentSlot slot : OTHER_SLOTS)
		{
			if (slot == item.getSlot() || slot == EquipmentSlot.SHIELD && weapon.map(EquipmentItem::isTwoHanded)
				.orElse(false))
			{
				continue;
			}
			List<EquipmentItem> inFamily = new ArrayList<>();
			inFamily.add(null);
			for (EquipmentItem other : pool.slot(slot))
			{
				if (!Collections.disjoint(other.getEffects(), family))
				{
					inFamily.add(other);
				}
			}
			if (inFamily.size() > 1)
			{
				slots.add(slot);
				members.add(inFamily);
				// Capped so the product cannot overflow past the limit check below.
				combos = (int) Math.min((long) combos * inFamily.size(), MAX_RELEVANCE_COMBOS + 1L);
			}
		}
		boolean result = combos > MAX_RELEVANCE_COMBOS
			|| anyCombinationApplies(0, new EnumMap<>(EquipmentSlot.class), slots, members, item, weapon, style, spell,
			cs, at, family);
		relevanceCache.put(key, result);
		return result;
	}

	private boolean anyCombinationApplies(int index, Map<EquipmentSlot, EquipmentItem> chosen,
		List<EquipmentSlot> slots, List<List<EquipmentItem>> members, EquipmentItem item, Optional<EquipmentItem> weapon,
		WeaponStyle style, Optional<Spell> spell, CombatStyle cs, AttackType at, Set<Effect> family)
	{
		if (index < slots.size())
		{
			for (EquipmentItem m : members.get(index))
			{
				if (m == null)
				{
					chosen.remove(slots.get(index));
				}
				else
				{
					chosen.put(slots.get(index), m);
				}
				if (anyCombinationApplies(index + 1, chosen, slots, members, item, weapon, style, spell, cs, at,
					family))
				{
					return true;
				}
			}
			chosen.remove(slots.get(index));
			return false;
		}
		Map<EquipmentSlot, EquipmentItem> items = new EnumMap<>(chosen);
		items.put(item.getSlot(), item);
		weapon.ifPresent(w -> items.put(EquipmentSlot.WEAPON, w));
		CombatContext c = new CombatContext(Loadout.of(items, style, spell), request.getProfile(),
			request.getMonster(), assumptions, cs, at);
		return effects.anyApplies(c, family);
	}

	/** Fired ammunition without a relevant effect only matters through its two bonuses: keep the Pareto front. */
	private List<Choice> pruneAmmo(List<Choice> ammo, Optional<EquipmentItem> weapon, WeaponStyle style,
		Optional<Spell> spell, CombatStyle cs, AttackType at)
	{
		List<Choice> out = new ArrayList<>();
		List<Point> plain = new ArrayList<>();
		for (Choice c : ammo)
		{
			// Broad ammunition decides whether leafy monsters can be damaged at all (DamageRules), so it stays.
			if (requiredIds.contains(c.item.getId()) || c.item.getEffects().contains(Effect.BROAD_AMMO)
				|| !c.item.getEffects().isEmpty() && relevant(c.item, weapon, style, spell, cs, at))
			{
				out.add(c);
			}
			else
			{
				plain.add(point(c.item, cs, at));
			}
		}
		for (Point p : pareto(plain))
		{
			out.add(new Choice(p.item));
		}
		return out;
	}

	private boolean requiredSatisfied(Map<EquipmentSlot, EquipmentItem> items)
	{
		for (Set<Integer> anyOf : required)
		{
			boolean met = false;
			for (EquipmentItem item : items.values())
			{
				if (anyOf.contains(item.getId()))
				{
					met = true;
					break;
				}
			}
			if (!met)
			{
				return false;
			}
		}
		return true;
	}

	// ---- plain fronts

	private Point point(EquipmentItem item, CombatStyle cs, AttackType at)
	{
		return new Point(accuracy(item, cs, at), damage(item, cs), tieScore(item), item);
	}

	private List<Point> combinedFront(Map<EquipmentSlot, List<Point>> fronts, int mask)
	{
		List<Point> acc = Collections.singletonList(new Point(0, 0, 0, null));
		for (Map.Entry<EquipmentSlot, List<Point>> e : fronts.entrySet())
		{
			if ((mask & 1 << e.getKey().ordinal()) == 0)
			{
				continue;
			}
			List<Point> next = new ArrayList<>(acc.size() * e.getValue().size());
			for (Point a : acc)
			{
				for (Point b : e.getValue())
				{
					next.add(new Point(a.accuracy + b.accuracy, a.damage + b.damage, a.tie + b.tie, b.item, a));
				}
			}
			acc = pareto(next);
		}
		return acc;
	}

	/**
	 * Points not dominated in (accuracy, damage, worn items); of points equal in those, the best tie-break is kept.
	 * The full tie-break score is not a dimension: nearly every item differs in defence, so almost nothing would be
	 * pruned and a large bank would take seconds. The worn count has few values, so it costs little and a worn item
	 * still wins an exact DPS tie. Defence and charges decide only between equal sums.
	 */
	static List<Point> pareto(List<Point> points)
	{
		List<Point> sorted = new ArrayList<>(points);
		sorted.sort((x, y) ->
		{
			if (x.accuracy != y.accuracy)
			{
				return Integer.compare(y.accuracy, x.accuracy);
			}
			if (x.damage != y.damage)
			{
				return Integer.compare(y.damage, x.damage);
			}
			return Double.compare(y.tie, x.tie);
		});
		List<Point> kept = new ArrayList<>();
		for (Point p : sorted)
		{
			boolean dominated = false;
			for (Point k : kept)
			{
				if (k.accuracy >= p.accuracy && k.damage >= p.damage && worn(k) >= worn(p))
				{
					dominated = true;
					break;
				}
			}
			if (!dominated)
			{
				kept.add(p);
			}
		}
		return kept;
	}

	/** Worn items in the point: the tie score's million-weighted part (defence and charges stay far below it). */
	private static long worn(Point p)
	{
		return Math.round(p.tie / 1_000_000);
	}

	static int accuracy(EquipmentItem item, CombatStyle cs, AttackType at)
	{
		EquipmentItem.AttackBonuses o = item.getOffence();
		switch (cs)
		{
			case MELEE:
				return at == AttackType.STAB ? o.getStab() : at == AttackType.SLASH ? o.getSlash() : o.getCrush();
			case RANGED:
				return o.getRanged();
			default:
				return o.getMagic();
		}
	}

	static int damage(EquipmentItem item, CombatStyle cs)
	{
		switch (cs)
		{
			case MELEE:
				return item.getBonuses().getStrength();
			case RANGED:
				return item.getBonuses().getRangedStrength();
			default:
				return (int) Math.round(item.getBonuses().getMagicDamage() * 10);
		}
	}

	/**
	 * Tie-break when DPS is equal: currently worn items first, then defence against the monster's
	 * attack styles, then items that use no charges. Weighted so each criterion outranks the next.
	 */
	private double tieScore(EquipmentItem item)
	{
		double score = pool.isWorn(item) ? 1_000_000 : 0;
		score += defence(item, request.getMonster()) * 10;
		if (usesCharges(item))
		{
			score -= 1;
		}
		return score;
	}

	static int defence(EquipmentItem item, Monster monster)
	{
		EquipmentItem.DefenceBonuses d = item.getDefence();
		Set<AttackStyle> styles = ImmutableSet.copyOf(monster.getAttackStyles());
		int total = 0;
		if (styles.contains(AttackStyle.STAB) || styles.contains(AttackStyle.MELEE))
		{
			total += d.getStab();
		}
		if (styles.contains(AttackStyle.SLASH) || styles.contains(AttackStyle.MELEE))
		{
			total += d.getSlash();
		}
		if (styles.contains(AttackStyle.CRUSH) || styles.contains(AttackStyle.MELEE))
		{
			total += d.getCrush();
		}
		if (styles.contains(AttackStyle.RANGED))
		{
			total += d.getRanged();
		}
		if (styles.contains(AttackStyle.MAGIC))
		{
			total += d.getMagic();
		}
		return total;
	}

	/** Consumed ammunition and charged versions cost something to use. */
	static boolean usesCharges(EquipmentItem item)
	{
		return CandidatePool.isProjectile(item) || item.getVersion().map(v -> v.startsWith("Charged")
			|| v.equals("Active") || v.equals("Activated")).orElse(false)
			|| item.getSlot() == EquipmentSlot.WEAPON && item.getWeaponCategory().map(c -> c.equals("THROWN")
			|| c.equals("CHINCHOMPAS") || c.startsWith("POWERED")).orElse(false);
	}

	private void checkCancelled()
	{
		if (cancelled.getAsBoolean())
		{
			throw new CancellationException("gear optimisation cancelled");
		}
	}

	// ---- small types

	/** A partial sum over plain slots, linked to the choice that produced it. */
	static final class Point
	{
		final int accuracy;
		final int damage;
		final double tie;
		final EquipmentItem item;
		final Point previous;

		Point(int accuracy, int damage, double tie, EquipmentItem item)
		{
			this(accuracy, damage, tie, item, null);
		}

		Point(int accuracy, int damage, double tie, EquipmentItem item, Point previous)
		{
			this.accuracy = accuracy;
			this.damage = damage;
			this.tie = tie;
			this.item = item;
			this.previous = previous;
		}
	}

	/** An explicit choice in one slot; {@link #PLAIN} means "take this slot from the plain front". */
	private static final class Choice
	{
		static final Choice PLAIN = new Choice(null);
		final EquipmentItem item;

		Choice(EquipmentItem item)
		{
			this.item = item;
		}
	}

	@Value
	static class Found
	{
		Loadout loadout;
		DpsResult dps;
		double tie;
	}

	private static final class Best
	{
		Found found;

		void offer(Found candidate)
		{
			if (found == null)
			{
				found = candidate;
				return;
			}
			double diff = candidate.dps.getDps() - found.dps.getDps();
			if (diff > EPSILON || Math.abs(diff) <= EPSILON && candidate.tie > found.tie)
			{
				found = candidate;
			}
		}
	}
}
