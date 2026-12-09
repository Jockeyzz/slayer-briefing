package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.DpsModifier;
import com.slayercompanion.combat.ModifierSource;
import com.slayercompanion.data.Effect;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The full {@link ModifierSource}: every implemented effect, in the order its multipliers are floored. Where the wiki
 * leaves the order open, it matches the osrs-dps-calc reference calculator used in tests. Effects not implemented are
 * listed in {@code combat/UNSUPPORTED.md}.
 */
public final class EffectModifierSource implements ModifierSource
{
	/** Tags the core calculator handles itself (powered staves' built-in spells; see DpsCalculator). */
	public static final Set<Effect> CORE_TAGS = ImmutableSet.of(Effect.POWERED_TRIDENT_OF_THE_SEAS,
		Effect.POWERED_TRIDENT_OF_THE_SWAMP, Effect.POWERED_SANGUINESTI, Effect.POWERED_TUMEKENS_SHADOW,
		Effect.POWERED_WARPED_SCEPTRE, Effect.POWERED_ACCURSED_SCEPTRE, Effect.POWERED_THAMMARONS_SCEPTRE,
		Effect.POWERED_EYE_OF_AYAK, Effect.CRYSTAL_BOW);

	private final List<ConditionalModifier> modifiers;

	public EffectModifierSource()
	{
		SlayerHelmetEffect slayerHelmet = new SlayerHelmetEffect();
		DemonbaneEffect demonbane = new DemonbaneEffect();
		DragonbaneEffect dragonbane = new DragonbaneEffect();
		WildernessWeaponEffect wilderness = new WildernessWeaponEffect();
		modifiers = ImmutableList.of(
			new VoidEffect(),
			new CrystalArmourEffect(),
			new SalveEffect(),
			slayerHelmet,
			new RangedDamagePoolEffect(slayerHelmet, demonbane, dragonbane, wilderness),
			new TwistedBowEffect(),
			new InquisitorEffect(),
			new ObsidianEffect(),
			demonbane,
			dragonbane,
			new LeafBladedBattleaxeEffect(),
			new KerisEffect(),
			new VampyreEffect(),
			wilderness,
			new SlayersStaffEffect(),
			new ChaosGauntletsEffect(),
			new SmokeStaffEffect(),
			new DemonbaneSpellEffect(),
			new ElementalWeaknessEffect(),
			new TomeEffect(),
			new SanguinestiEffect(),
			new DamageReductionEffect(),
			new ImmunityEffect());
	}

	@Override
	public List<DpsModifier> modifiersFor(CombatContext context)
	{
		List<DpsModifier> applying = new ArrayList<>(4);
		for (ConditionalModifier m : modifiers)
		{
			if (m.appliesTo(context))
			{
				applying.add(m);
			}
		}
		return applying;
	}

	/**
	 * Tags that act together with {@code tags}: the union of the tags of every modifier implementing one of them (all
	 * void pieces for a void helm; the slayer helmet and the ranged damage pool for an imbued helmet).
	 */
	public Set<Effect> familyOf(Set<Effect> tags)
	{
		Set<Effect> family = EnumSet.noneOf(Effect.class);
		family.addAll(tags);
		for (ConditionalModifier m : modifiers)
		{
			if (!Collections.disjoint(m.tags(), tags))
			{
				family.addAll(m.tags());
			}
		}
		return family;
	}

	/** Whether a modifier implementing one of {@code tags} applies in this context. */
	public boolean anyApplies(CombatContext context, Set<Effect> tags)
	{
		for (ConditionalModifier m : modifiers)
		{
			if (!Collections.disjoint(m.tags(), tags) && m.appliesTo(context))
			{
				return true;
			}
		}
		return false;
	}

	/** Every effect tag an implemented modifier handles. */
	public Set<Effect> implementedTags()
	{
		ImmutableSet.Builder<Effect> tags = ImmutableSet.builder();
		modifiers.forEach(m -> tags.addAll(m.tags()));
		return tags.build();
	}
}
