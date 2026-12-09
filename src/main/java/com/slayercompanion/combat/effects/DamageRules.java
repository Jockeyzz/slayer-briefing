package com.slayercompanion.combat.effects;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Effect;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.MonsterAttribute;
import com.slayercompanion.data.Spell;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Monster-side rules deciding whether a loadout can damage a monster at all. The gear optimiser uses
 * {@link #canDamage} as a hard constraint; the DPS engine turns a "cannot" into zero damage on every hit (accuracy is
 * unchanged), which is also what the wiki DPS calculator reports.
 *
 * <p>Rules and sources:
 * <ul>
 * <li>{@code leafy} (turoth, kurask): only leaf-bladed weapons, broad arrows/bolts fired from a bow/crossbow, or Magic
 *     Dart (https://oldschool.runescape.wiki/w/Turoth, https://oldschool.runescape.wiki/w/Kurask).</li>
 * <li>{@code vampyre2}: only silver weapons, or any melee weapon with Efaritay's aid worn; {@code vampyre3}: only the
 *     Ivandis and blisterwood flails (https://oldschool.runescape.wiki/w/Vampyre, https://oldschool.runescape.wiki/w/Efaritay's_aid).
 *     Silver weapons known to the data: the flails and the Silverlight family.</li>
 * <li>{@code flying} (aviansies, Kree'arra, Dawn): no melee except halberds (https://oldschool.runescape.wiki/w/Aviansie,
 *     https://oldschool.runescape.wiki/w/Kree'arra, https://oldschool.runescape.wiki/w/Grotesque_Guardians).</li>
 * <li>Demonbane spells "can only be cast on demonic creatures" (https://oldschool.runescape.wiki/w/Demonbane_spells).</li>
 * <li>By name (no attribute in the data): see {@link #IMMUNE_STYLES}.</li>
 * </ul>
 */
public final class DamageRules
{
	/**
	 * Styles that deal no damage, by monster name. Kraken and cave kraken: melee cannot reach or is immune
	 * (https://oldschool.runescape.wiki/w/Kraken, https://oldschool.runescape.wiki/w/Cave_kraken); Zulrah: melee cannot
	 * reach, halberds excepted (https://oldschool.runescape.wiki/w/Zulrah); Dusk: immune to magic and ranged
	 * (https://oldschool.runescape.wiki/w/Grotesque_Guardians); TzKal-Zuk: melee cannot reach
	 * (https://oldschool.runescape.wiki/w/TzKal-Zuk); The Leviathan: melee cannot reach
	 * (https://oldschool.runescape.wiki/w/The_Leviathan); Cyclops (every version in the data is a Warriors' Guild
	 * cyclops): immune to ranged and magic (https://oldschool.runescape.wiki/w/Cyclops).
	 */
	static final Map<String, Set<CombatStyle>> IMMUNE_STYLES = ImmutableMap.<String, Set<CombatStyle>>builder()
		.put("Kraken", ImmutableSet.of(CombatStyle.MELEE))
		.put("Cave kraken", ImmutableSet.of(CombatStyle.MELEE))
		.put("Zulrah", ImmutableSet.of(CombatStyle.MELEE))
		.put("Dusk", ImmutableSet.of(CombatStyle.MAGIC, CombatStyle.RANGED))
		.put("TzKal-Zuk", ImmutableSet.of(CombatStyle.MELEE))
		.put("The Leviathan", ImmutableSet.of(CombatStyle.MELEE))
		.put("Cyclops", ImmutableSet.of(CombatStyle.MAGIC, CombatStyle.RANGED))
		.build();
	/** Monsters whose melee immunity halberds get around (Zulrah; flying monsters are handled by attribute). */
	private static final Set<String> HALBERD_REACHES = ImmutableSet.of("Zulrah");
	private static final String HALBERD_CATEGORY = "POLEARM";

	private DamageRules()
	{
	}

	/**
	 * Whether attacks with {@code loadout} can damage {@code monster}. A loadout whose style does not attack can
	 * damage nothing.
	 */
	public static boolean canDamage(Loadout loadout, Monster monster)
	{
		Optional<CombatStyle> style = loadout.getSpell().isPresent() ? Optional.of(CombatStyle.MAGIC)
			: loadout.getStyle().combatStyle();
		if (!style.isPresent())
		{
			return false;
		}
		CombatStyle s = style.get();
		Set<CombatStyle> immune = IMMUNE_STYLES.get(monster.getName());
		if (immune != null && immune.contains(s) && !(s == CombatStyle.MELEE
			&& HALBERD_REACHES.contains(monster.getName()) && halberd(loadout)))
		{
			return false;
		}
		Set<MonsterAttribute> attributes = monster.getAttributes();
		if (loadout.getSpell().map(DamageRules::isDemonbaneSpell).orElse(false)
			&& !attributes.contains(MonsterAttribute.DEMON))
		{
			return false;
		}
		if (attributes.contains(MonsterAttribute.FLYING) && s == CombatStyle.MELEE && !halberd(loadout))
		{
			return false;
		}
		if (attributes.contains(MonsterAttribute.LEAFY) && !leafbane(loadout, s))
		{
			return false;
		}
		int tier = vampyreTier(monster);
		if (tier == 3)
		{
			return s == CombatStyle.MELEE
				&& (Gear.wields(loadout, Effect.IVANDIS_FLAIL) || Gear.wields(loadout, Effect.BLISTERWOOD_FLAIL));
		}
		if (tier == 2)
		{
			return s == CombatStyle.MELEE && (wieldsSilver(loadout) || Gear.wears(loadout, Effect.EFARITAYS_AID));
		}
		return true;
	}

	/** Vampyre tier 1-3 from the attributes; 0 for non-vampyres. */
	static int vampyreTier(Monster monster)
	{
		Set<MonsterAttribute> a = monster.getAttributes();
		return a.contains(MonsterAttribute.VAMPYRE3) ? 3 : a.contains(MonsterAttribute.VAMPYRE2) ? 2
			: a.contains(MonsterAttribute.VAMPYRE1) ? 1 : 0;
	}

	/** Silver weapons the data can recognise: the vampyre flails and the Silverlight family. */
	static boolean wieldsSilver(Loadout loadout)
	{
		return Gear.wields(loadout, Effect.IVANDIS_FLAIL) || Gear.wields(loadout, Effect.BLISTERWOOD_FLAIL)
			|| Gear.wields(loadout, Effect.SILVERLIGHT) || Gear.wields(loadout, Effect.DARKLIGHT)
			|| Gear.wields(loadout, Effect.ARCLIGHT) || Gear.wields(loadout, Effect.EMBERLIGHT);
	}

	static boolean isMagicDart(Spell spell)
	{
		return "MAGIC_DART".equals(spell.getMaxHitFormula().orElse(null));
	}

	static boolean isDemonbaneSpell(Spell spell)
	{
		return spell.getName().endsWith(" Demonbane");
	}

	private static boolean halberd(Loadout loadout)
	{
		return loadout.weapon().flatMap(EquipmentItem::getWeaponCategory).map(HALBERD_CATEGORY::equals).orElse(false);
	}

	private static boolean leafbane(Loadout loadout, CombatStyle style)
	{
		switch (style)
		{
			case MELEE:
				return Gear.wields(loadout, Effect.LEAF_BLADED) || Gear.wields(loadout, Effect.LEAF_BLADED_BATTLEAXE);
			case RANGED:
				String category = loadout.weapon().flatMap(EquipmentItem::getWeaponCategory).orElse("");
				return ("BOW".equals(category) || "CROSSBOW".equals(category)) && Gear.wears(loadout, Effect.BROAD_AMMO);
			default:
				return loadout.getSpell().map(DamageRules::isMagicDart).orElse(false);
		}
	}
}
