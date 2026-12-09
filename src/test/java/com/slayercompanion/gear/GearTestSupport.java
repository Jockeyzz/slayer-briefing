package com.slayercompanion.gear;

import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Spellbook;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;

/**
 * Hand-built players and inventories for the gear tests, from real items in the bundled data.
 */
final class GearTestSupport
{
	/** 99 combat stats, standard spellbook, members, the quests items in these tests need. */
	static final PlayerProfile MAXED = maxedWithQuests();

	private GearTestSupport()
	{
	}

	static PlayerProfile.PlayerProfileBuilder levels(int level)
	{
		PlayerProfile.PlayerProfileBuilder b = PlayerProfile.builder().members(true);
		for (Skill s : new Skill[]{Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.MAGIC,
			Skill.HITPOINTS, Skill.PRAYER, Skill.SLAYER})
		{
			b.level(s, level);
		}
		return b.combatLevel(level >= 99 ? 126 : 3);
	}

	private static PlayerProfile maxedWithQuests()
	{
		return levels(99).spellbook(Optional.of(Spellbook.STANDARD)).quest(Quest.MONKEY_MADNESS_I, QuestState.FINISHED)
			.quest(Quest.DRAGON_SLAYER_I, QuestState.FINISHED).quest(Quest.LEGENDS_QUEST, QuestState.FINISHED)
			.quest(Quest.UNDERGROUND_PASS, QuestState.FINISHED).build();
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

	/** Owned items in the bank, one each unless the item is ammunition-like (1,000). */
	static OwnedItems bank(EquipmentItem... items)
	{
		OwnedItems.Builder b = OwnedItems.builder().seen(ItemStorage.BANK);
		for (EquipmentItem i : items)
		{
			b.add(ItemStorage.BANK, i.getId(), CandidatePool.isProjectile(i) ? 1000 : 1);
		}
		return b.build();
	}

	static OwnedItems.Builder bankBuilder(EquipmentItem... items)
	{
		OwnedItems.Builder b = OwnedItems.builder().seen(ItemStorage.BANK);
		for (EquipmentItem i : items)
		{
			b.add(ItemStorage.BANK, i.getId(), CandidatePool.isProjectile(i) ? 1000 : 1);
		}
		return b;
	}

	/** Runes for the standard elemental spells, plenty of each. */
	static OwnedItems.Builder withRunes(OwnedItems.Builder b)
	{
		for (int rune : new int[]{ItemID.AIRRUNE, ItemID.WATERRUNE, ItemID.EARTHRUNE, ItemID.FIRERUNE,
			ItemID.MINDRUNE, ItemID.CHAOSRUNE, ItemID.DEATHRUNE, ItemID.BLOODRUNE, ItemID.WRATHRUNE})
		{
			b.add(ItemStorage.BANK, rune, 100_000);
		}
		return b;
	}

	static GearRequest.GearRequestBuilder request(PlayerProfile profile, OwnedItems owned, String monsterKey)
	{
		return GearRequest.builder().profile(profile).owned(owned).monster(monster(monsterKey));
	}
}
