package com.slayercompanion.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.task.SlayerTask;
import java.util.EnumSet;
import java.util.NoSuchElementException;
import java.util.OptionalInt;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;

public class ValueTypesTest
{
	@Test
	public void knownDistinguishesUnknownFromValues()
	{
		assertTrue(Known.of(3).isKnown());
		assertFalse(Known.unknown().isKnown());
		assertEquals(Known.of(6), Known.of(3).map(x -> x * 2));
		assertEquals(7, (int) Known.<Integer>unknown().orElse(7));
		assertNotEquals(Known.of(1), Known.unknown());
	}

	@Test(expected = NoSuchElementException.class)
	public void unknownHasNoValue()
	{
		Known.unknown().get();
	}

	@Test
	public void taskKeyEqualityAndOrder()
	{
		assertEquals(TaskKey.of(98), TaskKey.of(98, OptionalInt.empty()));
		assertNotEquals(TaskKey.of(98), TaskKey.boss(98, 1));
		assertTrue(TaskKey.of(98).compareTo(TaskKey.boss(98, 1)) < 0);
		assertEquals(OptionalInt.of(4), TaskKey.boss(98, 4).getBossSublistId());
	}

	@Test
	public void ownedItemsSumsStoragesAndIgnoresPlaceholders()
	{
		OwnedItems items = OwnedItems.builder()
			.add(ItemStorage.INVENTORY, 385, 5)
			.add(ItemStorage.BANK, 385, 100)
			.add(ItemStorage.BANK, 4151, 0)
			.build();
		assertEquals(105, items.quantity(385));
		assertEquals(5, items.quantity(385, EnumSet.of(ItemStorage.INVENTORY)));
		assertFalse(items.owns(4151));
		assertTrue(items.isBankKnown());
		assertFalse(OwnedItems.empty().isBankKnown());
		assertFalse(items.getBankCapturedAt().isPresent());
	}

	@Test
	public void emptyBankIsStillKnown()
	{
		assertTrue(OwnedItems.builder().seen(ItemStorage.BANK).build().isBankKnown());
	}

	@Test
	public void profileDefaults()
	{
		PlayerProfile p = PlayerProfile.builder().level(Skill.ATTACK, 60).build();
		assertEquals(60, p.level(Skill.ATTACK));
		assertEquals(1, p.level(Skill.SLAYER));
		assertEquals(10, p.level(Skill.HITPOINTS));
		assertEquals(QuestState.NOT_STARTED, p.questState(Quest.DRAGON_SLAYER_I));
		assertFalse(p.getAccountType().isIronman());
		assertFalse(p.getSpellbook().isPresent());
	}

	@Test
	public void slayerTaskDefaults()
	{
		SlayerTask t = SlayerTask.builder().key(TaskKey.of(42)).name("Abyssal Demons").remaining(120).build();
		assertFalse(t.getMaster().isPresent());
		assertFalse(t.getKonarAreaId().isPresent());
	}
}
