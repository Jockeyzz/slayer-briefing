package com.slayercompanion.combat;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.RangedType;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.Stance;
import com.slayercompanion.data.WeaponStyle;
import com.slayercompanion.player.PlayerProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.runelite.api.Skill;

/**
 * Player-versus-monster DPS from the OSRS Wiki formula pages (summarised in docs/research/dps-formulas.md).
 * Pure: no client access, safe on any thread. Special effects come from the {@link ModifierSource}.
 *
 * <p>All level, roll and max-hit arithmetic is integer, flooring exactly where the formula pages floor.
 */
public final class DpsCalculator
{
	/** https://oldschool.runescape.wiki/w/Attack_speed: unarmed attacks take 4 ticks. */
	static final int UNARMED_SPEED = 4;
	/** https://oldschool.runescape.wiki/w/Attack_speed: "The speed of all combat spells is 5". */
	static final int SPELL_SPEED = 5;

	private final Collection<Spell> allSpells;
	private final ModifierSource modifierSource;

	/**
	 * @param allSpells every spell in the data, for the elemental tier rule of {@link MagicBaseMaxHit}
	 */
	public DpsCalculator(Collection<Spell> allSpells, ModifierSource modifierSource)
	{
		this.allSpells = ImmutableList.copyOf(allSpells);
		this.modifierSource = modifierSource;
	}

	/**
	 * @throws IllegalArgumentException if the loadout's style does not attack and no spell is cast
	 */
	public DpsResult calculate(Loadout loadout, PlayerProfile profile, Monster monster, CombatAssumptions assumptions)
	{
		WeaponStyle style = loadout.getStyle();
		AttackType attackType = loadout.getSpell().isPresent() ? AttackType.MAGIC : style.getAttackType();
		Optional<CombatStyle> combatStyle = loadout.getSpell().isPresent()
			? Optional.of(CombatStyle.MAGIC) : style.combatStyle();
		if (!combatStyle.isPresent())
		{
			throw new IllegalArgumentException("style " + style.getName() + " does not attack");
		}
		CombatContext context = new CombatContext(loadout, profile, monster, assumptions, combatStyle.get(),
			attackType);
		List<DpsModifier> modifiers = modifierSource.modifiersFor(context);
		switch (combatStyle.get())
		{
			case MELEE:
				return melee(context, modifiers);
			case RANGED:
				return ranged(context, modifiers);
			default:
				return magic(context, modifiers);
		}
	}

	private DpsResult melee(CombatContext c, List<DpsModifier> modifiers)
	{
		OptionalInt speed = weaponSpeed(c.getLoadout());
		if (!speed.isPresent())
		{
			return DpsResult.unsupported("weapon cannot attack", c.getCombatStyle(), c.getAttackType());
		}
		EquipmentTotals totals = c.getLoadout().getTotals();

		// https://oldschool.runescape.wiki/w/Maximum_melee_hit step 1 and Damage_per_second/Melee step 3:
		// floor(visible level * prayer) + style bonus + 8; modifiers (void) multiply this sum and floor.
		int effAtk = floorPrayer(c, Skill.ATTACK, c.getAssumptions().accuracyPercent(CombatStyle.MELEE))
			+ styleBonus(c, Skill.ATTACK) + 8;
		int effStr = floorPrayer(c, Skill.STRENGTH, c.getAssumptions().damagePercent(CombatStyle.MELEE))
			+ styleBonus(c, Skill.STRENGTH) + 8;
		for (DpsModifier m : modifiers)
		{
			effAtk = m.effectiveAttackLevel(c, effAtk);
			effStr = m.effectiveStrengthLevel(c, effStr);
		}

		int attackBonus = totals.attackBonus(c.getAttackType());
		int baseMax = HitFormulas.baseMaxHit(effStr, totals.getStrength());
		Monster.MonsterDefence def = c.getMonster().getDefence();
		int defBonus = c.getAttackType() == AttackType.STAB ? def.getStab()
			: c.getAttackType() == AttackType.SLASH ? def.getSlash() : def.getCrush();
		// https://oldschool.runescape.wiki/w/Damage_per_second/Melee step 6: (Defence + 9) * (bonus + 64).
		int defRoll = HitFormulas.roll(c.getMonster().getSkills().getDefence() + 9, defBonus);
		return finish(c, modifiers, effAtk, effStr, attackBonus, totals.getStrength(),
			HitFormulas.roll(effAtk, attackBonus), defRoll, baseMax, baseMax, speed.getAsInt());
	}

	/** Ranged weapons whose max hit scales with Strength (by wiki item name, as DamageRules keys monsters). */
	private static final Set<String> STRENGTH_SCALED_RANGED = ImmutableSet.of("Eclipse atlatl");

	private DpsResult ranged(CombatContext c, List<DpsModifier> modifiers)
	{
		OptionalInt weaponSpeed = weaponSpeed(c.getLoadout());
		Optional<RangedType> rangedType = c.getLoadout().getStyle().getRangedType();
		if (!weaponSpeed.isPresent() || !rangedType.isPresent())
		{
			return DpsResult.unsupported("weapon cannot fire", c.getCombatStyle(), c.getAttackType());
		}
		if (c.getLoadout().getItems().values().stream().anyMatch(i -> STRENGTH_SCALED_RANGED.contains(i.getName())))
		{
			// https://oldschool.runescape.wiki/w/Eclipse_atlatl: its max hit uses the Strength level and melee strength
			// bonus, which this ranged formula does not model (combat/UNSUPPORTED.md).
			return DpsResult.unsupported("max hit uses Strength, not modelled", c.getCombatStyle(), c.getAttackType());
		}
		// https://oldschool.runescape.wiki/w/Damage_per_second/Ranged step 8: rapid is one tick faster.
		int speed = weaponSpeed.getAsInt() - (c.getLoadout().getStyle().getStance() == Stance.RAPID ? 1 : 0);
		EquipmentTotals totals = c.getLoadout().getTotals();

		// https://oldschool.runescape.wiki/w/Maximum_ranged_hit and Damage_per_second/Ranged step 4. Prayers multiply
		// accuracy and damage separately (Rigour 1.20 / 1.23); the accurate +3 applies to both.
		int effAtk = floorPrayer(c, Skill.RANGED, c.getAssumptions().accuracyPercent(CombatStyle.RANGED))
			+ styleBonus(c, Skill.RANGED) + 8;
		int effStr = floorPrayer(c, Skill.RANGED, c.getAssumptions().damagePercent(CombatStyle.RANGED))
			+ styleBonus(c, Skill.RANGED) + 8;
		for (DpsModifier m : modifiers)
		{
			effAtk = m.effectiveAttackLevel(c, effAtk);
			effStr = m.effectiveStrengthLevel(c, effStr);
		}

		int rangedStrength = totals.getRangedStrength() - unusedAmmoStrength(c.getLoadout());
		int baseMax = HitFormulas.baseMaxHit(effStr, rangedStrength);
		Monster.MonsterDefence def = c.getMonster().getDefence();
		int defBonus = rangedType.get() == RangedType.LIGHT ? def.getRangedLight()
			: rangedType.get() == RangedType.HEAVY ? def.getRangedHeavy() : def.getRangedStandard();
		// https://oldschool.runescape.wiki/w/Damage_per_second/Ranged step 6, against the style's defence group.
		int defRoll = HitFormulas.roll(c.getMonster().getSkills().getDefence() + 9, defBonus);
		return finish(c, modifiers, effAtk, effStr, totals.getRanged(), rangedStrength,
			HitFormulas.roll(effAtk, totals.getRanged()), defRoll, baseMax, baseMax, speed);
	}

	private DpsResult magic(CombatContext c, List<DpsModifier> modifiers)
	{
		Loadout loadout = c.getLoadout();
		int magicLevel = c.visibleLevel(Skill.MAGIC);
		OptionalInt base;
		int speed;
		boolean shadow = false;
		if (loadout.getSpell().isPresent())
		{
			Spell spell = loadout.getSpell().get();
			if (!spell.getRequiredWeaponIds().isEmpty() && !wieldsAnyOf(loadout, spell.getRequiredWeaponIds()))
			{
				return DpsResult.unsupported(spell.getName() + " needs a specific weapon", c.getCombatStyle(),
					c.getAttackType());
			}
			base = MagicBaseMaxHit.ofSpell(spell, magicLevel, allSpells);
			speed = SPELL_SPEED;
		}
		else
		{
			Optional<EquipmentItem> weapon = loadout.weapon();
			base = weapon.isPresent() ? MagicBaseMaxHit.ofPoweredStaff(weapon.get(), magicLevel) : OptionalInt.empty();
			// Powered staves attack at their own speed (https://oldschool.runescape.wiki/w/Attack_speed).
			speed = weapon.map(EquipmentItem::getSpeed).orElse(0);
			shadow = weapon.isPresent() && weapon.get().getEffects().contains(Effect.POWERED_TUMEKENS_SHADOW);
		}
		if (!base.isPresent() || speed <= 0)
		{
			return DpsResult.unsupported("spell max hit not modelled", c.getCombatStyle(), c.getAttackType());
		}

		// https://oldschool.runescape.wiki/w/Damage_per_second/Magic steps 2-3: floor(visible Magic * prayer) + style
		// bonus + 9. The style bonus is the data's invisible Magic boost (+2 on accurate powered staves, 0 when
		// autocasting or casting manually; see dps-formulas.md A1). Void multiplies the sum (A2, DpsModifier).
		int styleBonus = loadout.getSpell().isPresent() ? 0 : styleBonus(c, Skill.MAGIC);
		int effMagic = floorPrayer(c, Skill.MAGIC, c.getAssumptions().accuracyPercent(CombatStyle.MAGIC))
			+ styleBonus + 9;
		for (DpsModifier m : modifiers)
		{
			effMagic = m.effectiveAttackLevel(c, effMagic);
		}

		// https://oldschool.runescape.wiki/w/Maximum_magic_hit steps 1-2: flat additions to the base, floored, then
		// floor(effBase * (1 + min(1, magicDmg * shadowMult) + other additive bonuses)). Tenths of a percent keep the
		// pool exact. Tumeken's shadow triples equipment magic damage (shadowMult 3), capped at 100%; prayer damage is
		// outside it.
		int effBase = base.getAsInt();
		int pool = c.getAssumptions().magicDamagePermille();
		for (DpsModifier m : modifiers)
		{
			effBase = m.magicBaseMaxHit(c, effBase);
			pool += m.magicDamagePermille(c);
		}
		int gearMagicDamage = Math.min(1000, loadout.getTotals().getMagicDamagePermille() * (shadow ? 3 : 1));
		int baseMax = effBase * (1000 + gearMagicDamage + pool) / 1000;

		Monster m = c.getMonster();
		// https://oldschool.runescape.wiki/w/Damage_per_second/Magic step 5: the NPC's Magic level, not Defence.
		int defRoll = HitFormulas.roll(m.getSkills().getMagic() + 9, m.getDefence().getMagic());
		// https://oldschool.runescape.wiki/w/Tumeken's_shadow: its built-in spell multiplies the magic attack bonus of
		// worn equipment by three as well (four in the Tombs of Amascut, which the plugin does not cover).
		int attackBonus = loadout.getTotals().getMagic() * (shadow ? 3 : 1);
		return finish(c, modifiers, effMagic, 0, attackBonus, gearMagicDamage + pool,
			HitFormulas.roll(effMagic, attackBonus), defRoll, baseMax, effBase, speed);
	}

	/**
	 * @param baseMax max hit before {@link DpsModifier#maxHit} multipliers (shown in the breakdown)
	 * @param base what {@link DpsModifier#maxHit} receives as the base
	 */
	private static DpsResult finish(CombatContext c, List<DpsModifier> modifiers, int effAccuracy, int effDamage,
		int attackBonus, int damageBonus, int attackRoll, int defenceRoll, int baseMax, int base, int speed)
	{
		int maxRoll = baseMax;
		int baseAttackRoll = attackRoll;
		for (DpsModifier m : modifiers)
		{
			attackRoll = m.attackRoll(c, attackRoll);
			defenceRoll = m.defenceRoll(c, defenceRoll);
			maxRoll = m.maxHit(c, maxRoll, base);
		}
		for (DpsModifier m : modifiers)
		{
			attackRoll += m.attackRollBonus(c, baseAttackRoll);
		}
		double accuracy = HitFormulas.hitChance(attackRoll, defenceRoll);
		int flatArmour = flatArmour(c);
		double averageDamage = 0;
		int maxHit = 0;
		for (int roll = 0; roll <= maxRoll; roll++)
		{
			for (WeightedHit hit : dealt(c, modifiers, roll, 1.0 / (maxRoll + 1), flatArmour))
			{
				averageDamage += hit.getProbability() * hit.getDamage();
				maxHit = Math.max(maxHit, hit.getDamage());
			}
		}
		double expectedHit = accuracy * averageDamage;
		ImmutableList.Builder<String> names = ImmutableList.builder();
		modifiers.forEach(m -> names.add(m.name()));
		DpsResult.Breakdown breakdown = new DpsResult.Breakdown(effAccuracy, effDamage, attackBonus, damageBonus,
			attackRoll, defenceRoll, baseMax, names.build());
		return new DpsResult(Optional.empty(), c.getCombatStyle(), c.getAttackType(), maxHit, accuracy, speed,
			expectedHit, HitFormulas.dps(expectedHit, speed), breakdown);
	}

	/**
	 * Outcomes of one successful roll (a hit rolls uniformly in [0, max], so each roll has probability
	 * 1 / (max + 1)). A player's successful 0 is pushed up to 1 (https://oldschool.runescape.wiki/w/Successful_hit,
	 * stage 2; the DPS pages' max/2 + 1/(max+1)); post-roll modifiers then split or change it. Flat armour is
	 * subtracted from each final outcome, negative values adding damage, never below 0
	 * (https://oldschool.runescape.wiki/w/Flat_armour). An outcome a modifier reduced to 0 (an immunity) stays 0:
	 * negative flat armour does not let an immune target take damage (Dusk, -1 flat armour, is immune to ranged;
	 * https://oldschool.runescape.wiki/w/Grotesque_Guardians).
	 */
	private static List<WeightedHit> dealt(CombatContext c, List<DpsModifier> modifiers, int roll, double probability,
		int flatArmour)
	{
		List<WeightedHit> hits = new ArrayList<>(2);
		hits.add(new WeightedHit(probability, Math.max(1, roll)));
		for (DpsModifier m : modifiers)
		{
			List<WeightedHit> next = new ArrayList<>(hits.size() + 1);
			for (WeightedHit hit : hits)
			{
				m.postRoll(c, hit, next);
			}
			hits = next;
		}
		if (flatArmour != 0)
		{
			hits.replaceAll(h -> h.getDamage() == 0 ? h
				: new WeightedHit(h.getProbability(), Math.max(0, h.getDamage() - flatArmour)));
		}
		return hits;
	}

	/** https://oldschool.runescape.wiki/w/Flat_armour: melee and ranged only; player magic ignores it. */
	private static int flatArmour(CombatContext c)
	{
		return c.getCombatStyle() == CombatStyle.MAGIC ? 0 : c.getMonster().getDefence().getFlatArmour();
	}

	/** floor(visible level * prayer multiplier). */
	private static int floorPrayer(CombatContext c, Skill skill, int prayerPercent)
	{
		return HitFormulas.percent(c.visibleLevel(skill), prayerPercent);
	}

	/** Invisible stance bonus (https://oldschool.runescape.wiki/w/Combat_Options), from the weapon style data. */
	private static int styleBonus(CombatContext c, Skill skill)
	{
		return c.getLoadout().getStyle().getBoost().getOrDefault(skill, 0);
	}

	private static OptionalInt weaponSpeed(Loadout loadout)
	{
		Optional<EquipmentItem> weapon = loadout.weapon();
		if (!weapon.isPresent())
		{
			return OptionalInt.of(UNARMED_SPEED);
		}
		int speed = weapon.get().getSpeed();
		return speed > 0 ? OptionalInt.of(speed) : OptionalInt.empty();
	}

	/**
	 * Ranged strength of ammo the weapon does not fire. Darts, knives and chinchompas are themselves the projectile
	 * and the crystal bow makes its own ammunition (https://oldschool.runescape.wiki/w/Ranged_Strength), so arrows
	 * or bolts left in the ammo slot add nothing to their hits.
	 */
	private static int unusedAmmoStrength(Loadout loadout)
	{
		Optional<EquipmentItem> ammo = loadout.item(EquipmentSlot.AMMO);
		Optional<EquipmentItem> weapon = loadout.weapon();
		if (!ammo.isPresent() || !weapon.isPresent())
		{
			return ammo.map(a -> a.getBonuses().getRangedStrength()).orElse(0);
		}
		String category = weapon.get().getWeaponCategory().orElse("");
		boolean firesAmmo = ("BOW".equals(category) || "CROSSBOW".equals(category))
			&& !weapon.get().getEffects().contains(Effect.CRYSTAL_BOW);
		return firesAmmo ? 0 : ammo.get().getBonuses().getRangedStrength();
	}

	private static boolean wieldsAnyOf(Loadout loadout, List<Integer> weaponIds)
	{
		Optional<EquipmentItem> weapon = loadout.weapon();
		return weapon.isPresent()
			&& (weaponIds.contains(weapon.get().getId()) || weaponIds.contains(weapon.get().getCanonicalId()));
	}
}
