package com.slayercompanion.items;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.slayercompanion.SlayerCompanionConfig;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.fixtures.FakeRsProfileConfig;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public class OwnedItemsTrackerTest
{
	private static final String MAIN = "rsprofile.main";
	private static final String ALT = "rsprofile.alt";

	private static Item item(int id, int qty)
	{
		return new Item(id, qty);
	}

	@Test
	public void bankIsPersistedAndSurvivesARestart()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		h.fake.setContainer(InventoryID.INV, item(ItemID.SHARK, 10));
		h.fake.setContainer(InventoryID.BANK, item(ItemID.ABYSSAL_WHIP, 1), item(ItemID.LOBSTER, 250),
			item(ItemID.DRAGON_SCIMITAR, 1));
		h.fake.tick();

		OwnedItems before = h.owned();
		assertTrue(before.isBankKnown());
		assertEquals(Optional.of(ItemsHarness.START), before.getBankCapturedAt());
		assertEquals(250, before.quantity(ItemID.LOBSTER));
		assertTrue(h.config.stored(MAIN, SlayerCompanionConfig.GROUP, BankStore.KEY).startsWith("1;"));

		// Client restart: new tracker, same config storage, same inventory sent at login.
		ItemsHarness restarted = new ItemsHarness(h.config);
		restarted.fake.setContainerQuietly(InventoryID.INV, item(ItemID.SHARK, 10));
		restarted.clock.advance(Duration.ofHours(5));
		restarted.login(MAIN);

		OwnedItems after = restarted.owned();
		assertEquals(before, after);
		assertEquals("capture time is the original one, not the reload time",
			Optional.of(ItemsHarness.START), after.getBankCapturedAt());
	}

	@Test
	public void twoAccountsDoNotSeeEachOthersBank()
	{
		FakeRsProfileConfig config = new FakeRsProfileConfig();
		ItemsHarness h = new ItemsHarness(config).login(MAIN);
		h.fake.setContainer(InventoryID.BANK, item(ItemID.ABYSSAL_WHIP, 1));
		h.fake.tick();
		assertTrue(h.owned().owns(ItemID.ABYSSAL_WHIP));

		h.logout();
		assertFalse("logout forgets everything", h.owned().isBankKnown());
		assertFalse(h.owned().owns(ItemID.ABYSSAL_WHIP));

		h.login(ALT);
		assertFalse("the other account has never opened its bank", h.owned().isBankKnown());
		h.fake.setContainer(InventoryID.BANK, item(ItemID.DRAGON_SCIMITAR, 1));
		h.fake.tick();
		assertTrue(h.owned().owns(ItemID.DRAGON_SCIMITAR));
		assertFalse(h.owned().owns(ItemID.ABYSSAL_WHIP));

		h.logout();
		h.login(MAIN);
		assertTrue(h.owned().owns(ItemID.ABYSSAL_WHIP));
		assertFalse(h.owned().owns(ItemID.DRAGON_SCIMITAR));
	}

	@Test
	public void captureNotYetSavedIsNotWrittenToTheNextProfile()
	{
		FakeRsProfileConfig config = new FakeRsProfileConfig();
		String altBank = "1;1765195200000;" + ItemID.DRAGON_SCIMITAR;
		config.putRaw(ALT, SlayerCompanionConfig.GROUP, BankStore.KEY, altBank);
		ItemsHarness h = new ItemsHarness(config).login(MAIN);
		h.fake.setContainer(InventoryID.BANK, item(ItemID.ABYSSAL_WHIP, 1));
		// World hop to another world type before the tick that would save.
		config.switchProfile(h.fake, ALT);
		h.fake.tick();
		assertEquals(altBank, config.stored(ALT, SlayerCompanionConfig.GROUP, BankStore.KEY));
		assertNull(config.stored(MAIN, SlayerCompanionConfig.GROUP, BankStore.KEY));
		assertTrue(h.owned().owns(ItemID.DRAGON_SCIMITAR));
		assertFalse(h.owned().owns(ItemID.ABYSSAL_WHIP));

		// Same, to a profile that has never saved a bank.
		h.fake.setContainer(InventoryID.BANK, item(ItemID.ABYSSAL_WHIP, 1));
		config.switchProfile(h.fake, "rsprofile.third");
		h.fake.tick();
		assertNull(config.stored("rsprofile.third", SlayerCompanionConfig.GROUP, BankStore.KEY));
		assertFalse(h.owned().isBankKnown());
	}

	@Test
	public void neverScannedBankDiffersFromEmptyBank()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		assertFalse(h.owned().isBankKnown());
		assertEquals(Optional.empty(), h.owned().getBankCapturedAt());

		h.fake.setContainer(InventoryID.BANK);
		h.fake.tick();
		assertTrue(h.owned().isBankKnown());
		assertTrue(h.owned().contents(ItemStorage.BANK).isEmpty());
		assertEquals(Optional.of(ItemsHarness.START), h.owned().getBankCapturedAt());

		// The empty bank persists as known, too.
		ItemsHarness restarted = new ItemsHarness(h.config).login(MAIN);
		assertTrue(restarted.owned().isBankKnown());
	}

	@Test
	public void placeholdersFillersAndEmptySlotsAreNotOwned()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		h.fake.setContainer(InventoryID.BANK,
			item(ItemID.ABYSSAL_WHIP, 0),
			item(ItemID.BANK_FILLER, 1),
			item(-1, 0),
			item(ItemID.LOBSTER, 3));
		h.fake.tick();
		assertEquals(Set.of(ItemID.LOBSTER), h.owned().contents(ItemStorage.BANK).keySet());
		assertFalse(h.owned().owns(ItemID.ABYSSAL_WHIP));
	}

	@Test
	public void quantitiesAreSummedAcrossStorages()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		int notedLobster = 380;
		h.canonical.put(notedLobster, ItemID.LOBSTER);
		h.fake.setContainer(InventoryID.BANK, item(ItemID.LOBSTER, 100), item(ItemID.ABYSSAL_WHIP, 1));
		h.fake.setContainer(InventoryID.INV, item(ItemID.LOBSTER, 1), item(ItemID.LOBSTER, 1),
			item(notedLobster, 20));
		h.fake.setContainer(InventoryID.WORN, item(ItemID.ABYSSAL_WHIP, 1));
		h.fake.tick();

		OwnedItems owned = h.owned();
		assertEquals(122, owned.quantity(ItemID.LOBSTER));
		assertEquals(22, owned.quantity(ItemID.LOBSTER, EnumSet.of(ItemStorage.INVENTORY)));
		assertEquals(2, owned.quantity(ItemID.ABYSSAL_WHIP));
		assertEquals(EnumSet.of(ItemStorage.BANK, ItemStorage.WORN), owned.storagesOf(ItemID.ABYSSAL_WHIP));
		assertTrue(owned.ownsAny(Set.of(ItemID.SHARK, ItemID.LOBSTER)));
		assertFalse(owned.ownsAny(Set.of(ItemID.SHARK)));
		assertFalse(owned.owns(notedLobster));
	}

	/** Cases from the equipment hand-check table, resolved through the real equipment data. */
	@Test
	public void variantsCanonicaliseToStatBearingIds()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		h.fake.setContainer(InventoryID.BANK,
			// Black slayer helmet (i): regular, Soul Wars and Emir's Arena versions → Slayer helmet (i).
			item(ItemID.SLAYER_HELM_I_BLACK, 1), item(ItemID.SW_SLAYER_HELM_I_BLACK, 1),
			item(ItemID.PVPA_SLAYER_HELM_I_BLACK, 1),
			// Salve amulet(ei) and its Soul Wars copy.
			item(ItemID.NZONE_SALVE_AMULET_E, 1), item(ItemID.SW_SALVE_AMULET_E, 1),
			// Ahrim's hood, degraded 100.
			item(ItemID.BARROWS_AHRIM_HEAD_100, 1),
			// Ornamented whips and scimitar.
			item(ItemID.ABYSSAL_WHIP_LAVA, 1), item(ItemID.LEAGUE_3_WHIP, 1), item(ItemID.DRAGON_SCIMITAR_ORNAMENT, 1),
			// Charge states with different stats stay apart.
			item(ItemID.TOXIC_BLOWPIPE, 1), item(ItemID.TOXIC_BLOWPIPE_LOADED, 1),
			item(ItemID.TOTS_CHARGED, 1), item(ItemID.TOTS_UNCHARGED, 1),
			// Not equipment: unchanged.
			item(ItemID.SHARK, 5));
		h.fake.tick();

		OwnedItems owned = h.owned();
		assertEquals(3, owned.quantity(ItemID.SLAYER_HELM_I));
		assertEquals(2, owned.quantity(ItemID.NZONE_SALVE_AMULET_E));
		assertEquals(1, owned.quantity(ItemID.BARROWS_AHRIM_HEAD));
		assertEquals(2, owned.quantity(ItemID.ABYSSAL_WHIP));
		assertEquals(1, owned.quantity(ItemID.DRAGON_SCIMITAR));
		assertEquals(1, owned.quantity(ItemID.TOXIC_BLOWPIPE));
		assertEquals(1, owned.quantity(ItemID.TOXIC_BLOWPIPE_LOADED));
		assertEquals(1, owned.quantity(ItemID.TOTS_CHARGED));
		assertEquals(1, owned.quantity(ItemID.TOTS_UNCHARGED));
		assertEquals(5, owned.quantity(ItemID.SHARK));
		assertFalse(owned.owns(ItemID.SLAYER_HELM_I_BLACK));

		// Every owned equipment id is a stat record whose canonical id is itself.
		for (int id : owned.itemIds())
		{
			Optional<EquipmentItem> rec = h.data.item(id);
			rec.ifPresent(r -> assertEquals(r.getName(), id, r.getCanonicalId()));
		}
	}

	@Test
	public void persistedIdsAreNotDataCanonicalised()
	{
		// Data updates may regroup variants; the stored bank keeps the game's ids so it is never invalidated.
		ItemsHarness h = new ItemsHarness().login(MAIN);
		h.fake.setContainer(InventoryID.BANK, item(ItemID.SLAYER_HELM_I_BLACK, 1));
		h.fake.tick();
		assertEquals("1;" + ItemsHarness.START.toEpochMilli() + ";" + ItemID.SLAYER_HELM_I_BLACK,
			h.config.stored(MAIN, SlayerCompanionConfig.GROUP, BankStore.KEY));
	}

	@Test
	public void bankEventBurstSavesAndNotifiesOncePerTick()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		int notificationsBefore = h.notifications.size();
		int writesBefore = h.config.writes();
		for (int i = 1; i <= 25; i++)
		{
			h.fake.setContainer(InventoryID.BANK, item(ItemID.LOBSTER, i));
		}
		assertEquals("nothing published before the tick", notificationsBefore, h.notifications.size());
		h.fake.tick();
		h.fake.tick();
		assertEquals(notificationsBefore + 1, h.notifications.size());
		assertEquals(writesBefore + 1, h.config.writes());
		assertEquals(25, h.owned().quantity(ItemID.LOBSTER));
	}

	@Test
	public void unchangedContentsDoNotNotify()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		h.fake.setContainer(InventoryID.INV, item(ItemID.SHARK, 3));
		h.fake.tick();
		int count = h.notifications.size();
		h.fake.setContainer(InventoryID.INV, item(ItemID.SHARK, 3));
		h.fake.tick();
		assertEquals(count, h.notifications.size());
	}

	@Test
	public void bankRecaptureUpdatesTimestamp()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		h.fake.setContainer(InventoryID.BANK, item(ItemID.LOBSTER, 1));
		h.fake.tick();
		h.clock.advance(Duration.ofMinutes(30));
		h.fake.setContainer(InventoryID.BANK, item(ItemID.LOBSTER, 1));
		h.fake.tick();
		assertEquals(Optional.of(ItemsHarness.START.plus(Duration.ofMinutes(30))), h.owned().getBankCapturedAt());
	}

	@Test
	public void logoutClearsAndNotifies()
	{
		ItemsHarness h = new ItemsHarness().login(MAIN);
		h.fake.setContainer(InventoryID.INV, item(ItemID.SHARK, 3));
		h.fake.tick();
		h.logout();
		assertEquals(OwnedItems.empty(), h.owned());
		assertEquals(OwnedItems.empty(), h.notifications.get(h.notifications.size() - 1));
	}

	@Test
	public void startWhileLoggedInReadsContainersAndPersistedBank()
	{
		FakeRsProfileConfig config = new FakeRsProfileConfig();
		config.putRaw(MAIN, SlayerCompanionConfig.GROUP, BankStore.KEY, "1;1765195200000;4151,379:40");
		ItemsHarness h = new ItemsHarness(config);
		// Plugin enabled mid-session: no events have been seen, the profile is already active.
		h.fake.setGameStateQuietly(GameState.LOGGED_IN);
		h.fake.setContainerQuietly(InventoryID.WORN, item(ItemID.DRAGON_SCIMITAR, 1));
		config.switchProfile(h.fake, MAIN);
		h.tracker.requestRefresh();
		h.fake.runClientThread();

		OwnedItems owned = h.owned();
		assertTrue(owned.owns(ItemID.ABYSSAL_WHIP));
		assertEquals(40, owned.quantity(ItemID.LOBSTER));
		assertTrue(owned.storagesOf(ItemID.DRAGON_SCIMITAR).contains(ItemStorage.WORN));
		assertNotEquals(Optional.empty(), owned.getBankCapturedAt());
	}

	@Test
	public void runePouchIsRead()
	{
		ItemsHarness h = new ItemsHarness();
		// The pouch stores a rune type index; enum RUNEPOUCH_RUNE maps it to the item.
		h.fake.setEnumValue(EnumID.RUNEPOUCH_RUNE, 2, ItemID.FIRERUNE);
		h.fake.setEnumValue(EnumID.RUNEPOUCH_RUNE, 7, ItemID.DEATHRUNE);
		h.fake.setVarbitQuietly(VarbitID.RUNE_POUCH_TYPE_1, 2);
		h.fake.setVarbitQuietly(VarbitID.RUNE_POUCH_QUANTITY_1, 1000);
		h.fake.setVarbitQuietly(VarbitID.RUNE_POUCH_TYPE_4, 7);
		h.fake.setVarbitQuietly(VarbitID.RUNE_POUCH_QUANTITY_4, 250);
		h.login(MAIN);
		assertEquals(1000, h.owned().quantity(ItemID.FIRERUNE));
		assertEquals(Set.of(ItemStorage.RUNE_POUCH), h.owned().storagesOf(ItemID.DEATHRUNE));

		h.fake.setVarbit(VarbitID.RUNE_POUCH_QUANTITY_4, 0);
		h.fake.tick();
		assertFalse(h.owned().owns(ItemID.DEATHRUNE));
	}

	@Test
	public void withoutDataIdsAreKeptAndCanonicalisedOnceLoaded()
	{
		ItemsHarness h = new ItemsHarness();
		when(h.provider.get()).thenReturn(Optional.empty());
		h.login(MAIN);
		h.fake.setContainer(InventoryID.WORN, item(ItemID.SLAYER_HELM_I_BLACK, 1));
		h.fake.tick();
		assertTrue(h.owned().owns(ItemID.SLAYER_HELM_I_BLACK));

		when(h.provider.get()).thenReturn(Optional.of(h.data));
		h.tracker.requestRefresh();
		h.fake.runClientThread();
		assertTrue(h.owned().owns(ItemID.SLAYER_HELM_I));
		assertFalse(h.owned().owns(ItemID.SLAYER_HELM_I_BLACK));
	}

	@Test
	public void unreadablePersistedValueMeansNeverScanned()
	{
		FakeRsProfileConfig config = new FakeRsProfileConfig();
		config.putRaw(MAIN, SlayerCompanionConfig.GROUP, BankStore.KEY, "2;whatever");
		ItemsHarness h = new ItemsHarness(config).login(MAIN);
		assertFalse(h.owned().isBankKnown());
	}
}
