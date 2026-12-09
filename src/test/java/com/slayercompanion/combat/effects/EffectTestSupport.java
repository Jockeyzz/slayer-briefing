package com.slayercompanion.combat.effects;

import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.CombatContext;
import com.slayercompanion.combat.Loadout;
import com.slayercompanion.combat.WeightedHit;
import com.slayercompanion.data.AttackType;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Spell;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.WeaponStyle;
import com.slayercompanion.player.PlayerProfile;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Skill;

/**
 * Builds combat contexts from real items and monsters for the effect unit tests.
 */
final class EffectTestSupport
{
	static final PlayerProfile MAXED = PlayerProfile.builder().level(Skill.ATTACK, 99).level(Skill.STRENGTH, 99)
		.level(Skill.RANGED, 99).level(Skill.MAGIC, 99).build();
	static final CombatAssumptions ON_TASK = CombatAssumptions.NONE;
	static final CombatAssumptions OFF_TASK = CombatAssumptions.NONE.withOnSlayerTask(false);

	private EffectTestSupport()
	{
	}

	static GameData data()
	{
		return TestGameData.get();
	}

	/** The lowest-id item with this name and version ("" for none). */
	static EquipmentItem item(String name, String version)
	{
		return data().items().stream()
			.filter(i -> i.getName().equals(name) && i.getVersion().orElse("").equals(version))
			.min((a, b) -> Integer.compare(a.getId(), b.getId()))
			.orElseThrow(() -> new IllegalStateException("no item " + name + " / " + version));
	}

	static EquipmentItem item(String name)
	{
		return item(name, "");
	}

	static Monster monster(String key)
	{
		return data().monster(key).orElseThrow(() -> new IllegalStateException("no monster " + key));
	}

	static Spell spell(String name)
	{
		return data().spell(name).orElseThrow(IllegalStateException::new);
	}

	/** A loadout with the weapon's first style whose attack type is {@code type} (unarmed when no weapon). */
	static Loadout loadout(AttackType type, EquipmentItem... items)
	{
		return loadout(type, Optional.empty(), items);
	}

	static Loadout casting(Spell spell, EquipmentItem... items)
	{
		return loadout(AttackType.MAGIC, Optional.of(spell), items);
	}

	private static Loadout loadout(AttackType type, Optional<Spell> spell, EquipmentItem... items)
	{
		Map<EquipmentSlot, EquipmentItem> map = new EnumMap<>(EquipmentSlot.class);
		for (EquipmentItem item : items)
		{
			map.put(item.getSlot(), item);
		}
		String category = Optional.ofNullable(map.get(EquipmentSlot.WEAPON)).flatMap(EquipmentItem::getWeaponCategory)
			.orElse("UNARMED");
		WeaponStyle style = data().weaponCategory(category).orElseThrow(IllegalStateException::new).getStyles()
			.stream().filter(s -> s.getAttackType() == type).findFirst()
			.orElseThrow(() -> new IllegalStateException(category + " has no " + type + " style"));
		return Loadout.of(map, style, spell);
	}

	static CombatContext context(Loadout loadout, Monster monster, CombatAssumptions assumptions)
	{
		AttackType type = loadout.getSpell().isPresent() ? AttackType.MAGIC : loadout.getStyle().getAttackType();
		CombatStyle style = loadout.getSpell().isPresent() ? CombatStyle.MAGIC
			: loadout.getStyle().combatStyle().orElseThrow(IllegalStateException::new);
		return new CombatContext(loadout, MAXED, monster, assumptions, style, type);
	}

	static CombatContext context(Loadout loadout, Monster monster)
	{
		return context(loadout, monster, OFF_TASK);
	}

	static List<WeightedHit> postRoll(ConditionalModifier m, CombatContext c, int damage)
	{
		List<WeightedHit> out = new ArrayList<>();
		m.postRoll(c, new WeightedHit(1.0, damage), out);
		return out;
	}
}
