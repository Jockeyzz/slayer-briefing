package com.slayercompanion.combat;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Known;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.WeaponStyle;
import com.slayercompanion.player.PlayerProfile;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Skill;

/**
 * Real data lookups and synthetic items/monsters for the combat tests.
 */
final class CombatFixtures
{
	private CombatFixtures()
	{
	}

	static GameData data()
	{
		return TestGameData.get();
	}

	static DpsCalculator calculator()
	{
		return new DpsCalculator(data().spells(), ModifierSource.NONE);
	}

	static EquipmentItem item(int id)
	{
		return data().item(id).orElseThrow(IllegalStateException::new);
	}

	static Monster monster(String key)
	{
		return data().monster(key).orElseThrow(IllegalStateException::new);
	}

	static WeaponStyle style(String category, String name)
	{
		return data().weaponCategory(category).orElseThrow(IllegalStateException::new).getStyles().stream()
			.filter(s -> s.getName().equals(name)).findFirst().orElseThrow(IllegalStateException::new);
	}

	static PlayerProfile levels(int attack, int strength, int ranged, int magic)
	{
		return PlayerProfile.builder().level(Skill.ATTACK, attack).level(Skill.STRENGTH, strength)
			.level(Skill.RANGED, ranged).level(Skill.MAGIC, magic).build();
	}

	static PlayerProfile allLevels(int level)
	{
		return levels(level, level, level, level);
	}

	static Loadout loadout(WeaponStyle style, EquipmentItem... items)
	{
		Map<EquipmentSlot, EquipmentItem> map = new EnumMap<>(EquipmentSlot.class);
		for (EquipmentItem item : items)
		{
			map.put(item.getSlot(), item);
		}
		return Loadout.of(map, style, Optional.empty());
	}

	/** A non-weapon item with only the given offensive and strength bonuses. */
	static EquipmentItem bonusItem(EquipmentSlot slot, int attackBonus, int strength, int rangedAttack, int rangedStrength,
		int magicAttack, double magicDamage)
	{
		return new EquipmentItem(-1, "test item", Optional.empty(), slot,
			new EquipmentItem.AttackBonuses(attackBonus, attackBonus, attackBonus, magicAttack, rangedAttack),
			new EquipmentItem.DefenceBonuses(0, 0, 0, 0, 0),
			new EquipmentItem.OtherBonuses(strength, rangedStrength, magicDamage, 0), 0, Optional.empty(), false,
			Known.of(ImmutableList.of()), "test", Optional.empty(), ImmutableSet.of(), -1, "test");
	}

	/** {@code base} with another Defence level, uniform defence bonus and flat armour. */
	static Monster withDefence(Monster base, int defenceLevel, int magicLevel, int bonus, int flatArmour)
	{
		Monster.MonsterSkills s = base.getSkills();
		return new Monster(base.getKey(), base.getName(), base.getVersion(), base.getNpcIds(), base.getCombatLevel(),
			base.getSize(), base.getAttackSpeed(),
			new Monster.MonsterSkills(s.getHitpoints(), s.getAttack(), s.getStrength(), defenceLevel, magicLevel,
				s.getRanged()),
			base.getOffence(),
			new Monster.MonsterDefence(bonus, bonus, bonus, bonus, bonus, bonus, bonus, flatArmour),
			base.getAttributes(), base.getWeakness(), base.getAttackStyles(), base.getAttackStylesRaw(),
			base.getMaxHitRaw(), base.getPoison(), base.getPoisonRaw(), base.getSlayerLevel(), base.getSlayerXp(),
			base.getCannonImmune(), base.getBurnImmunity(), base.getTaskIds(), base.getSource());
	}
}
