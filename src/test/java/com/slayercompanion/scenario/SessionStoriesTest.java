package com.slayercompanion.scenario;

import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.slayercompanion.GameSession;
import com.slayercompanion.GameSession.Masters;
import com.slayercompanion.advice.InventoryItem;
import com.slayercompanion.advice.IronmanMode;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.config.MeleeBoost;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.player.PlayerProfile;
import com.slayercompanion.ui.overlay.OverlayLine;
import com.slayercompanion.ui.panel.PanelState;
import java.util.List;
import java.util.Locale;
import net.runelite.api.Item;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/**
 * Scenario simulator: player sessions told as stories, driving the whole plugin (real trackers, executor,
 * overlay and panel) through a {@link GameSession}. Each beat asserts what the player would see next.
 */
public class SessionStoriesTest
{
	/**
	 * A brand-new ironman logs in for the first time, gets cows from Turael, opens the bank as told, hops worlds,
	 * kills a few and finishes the task.
	 */
	@Test
	public void freshIronmanFirstTaskFromTurael() throws Exception
	{
		try (GameSession s = new GameSession().start())
		{
			assertEquals(PanelState.Status.LOGGED_OUT, s.shown().getStatus());
			assertTrue("nothing on the login screen", s.overlayLines().isEmpty());

			s.login(Archetypes.freshIronman(), "fresh-iron");
			assertEquals(PanelState.Status.NO_TASK, s.shown().getStatus());
			assertTrue("no task, no overlay", s.overlayLines().isEmpty());
			assertThat(s.panelText(), containsString("No slayer task"));

			s.assign("Cows", 15, Masters.TURAEL);
			List<String> lines = s.overlayLines();
			assertEquals("Cows | 15", lines.get(0));
			assertEquals("the bank hint closes the overlay until the bank is seen", "Open your bank once",
				lines.get(lines.size() - 1));
			assertThat(s.panelText(), containsString("Open your bank once"));
			assertThat(s.panelText(), containsString("Turael"));

			s.openBank();
			assertFalse(s.overlayLines().contains("Open your bank once"));
			assertThat(s.panelText(), not(containsString("Open your bank once")));
			assertThat(s.panelText(), containsString("Bank scanned"));
			ironmanNeverSuggestsCannonOrBurst(s);

			s.hop();
			assertEquals("a hop keeps the task", "Cows | 15", s.overlayLines().get(0));

			s.kill(3);
			assertEquals("Cows | 12", s.overlayLines().get(0));
			assertThat(s.panelText(), containsString("12 left"));

			s.finishTask();
			assertTrue("finished: overlay hidden", s.overlayLines().isEmpty());
			assertEquals(PanelState.Status.NO_TASK, s.shown().getStatus());
			s.stop();
		}
	}

	/**
	 * A mid-level ironman logs in with only their carried gear known: the plugin suggests the scimitar they wear.
	 * Opening the bank reveals Iban's staff, which is better, and both overlay and panel switch to it without the
	 * player touching anything.
	 */
	@Test
	public void midIronmanOpensTheBankAndTheAdviceImproves() throws Exception
	{
		try (GameSession s = new GameSession().start())
		{
			s.login(Archetypes.midIronman(), "mid-iron");
			s.assign("Hill Giants", 40, Masters.VANNAKA);
			assertThat(weaponLine(s), containsString("Dragon scimitar"));

			s.openBank();
			assertThat(weaponLine(s), containsString("Iban's staff"));
			assertEquals("the panel's tab follows the new best style", CombatStyle.MAGIC,
				s.advice().get().getGear().get().bestStyle().get());
			assertThat("loadout shown is the magic one", s.panelText(), containsString("Cast Iban Blast"));
			assertThat(s.panelText(), containsString("Iban Blast runes"));
			ironmanNeverSuggestsCannonOrBurst(s);

			s.kill(1);
			assertEquals("Hill Giants | 39", s.overlayLines().get(0));
			assertThat("a kill does not change the advice", weaponLine(s), containsString("Iban's staff"));
			s.stop();
		}
	}

	/**
	 * Konar sends a mid-level ironman to the Kalphite Lair. Without a rope (and without the Desert hard diary) the
	 * lair cannot be entered, and the plugin says why rather than sending them elsewhere. Picking up a rope fixes it.
	 */
	@Test
	public void konarAreaIsRespectedAndAMissingRopeIsExplained() throws Exception
	{
		try (GameSession s = new GameSession().start())
		{
			s.login(Archetypes.midIronman(), "mid-iron");
			s.openBank();
			s.assignKonar("Kalphites", 50, 11);
			assertThat(s.panelText(), containsString("Konar quo Maten in Kalphite Lair"));
			assertEquals("No reachable location", s.overlayLines().get(1));
			assertThat(s.panelText(), containsString("Needs Rope"));
			assertThat("never a location outside Konar's area", s.panelText(), not(containsString("Kalphite Cave")));

			s.inventory(new Item(ItemID.ROPE, 1));
			assertThat(s.overlayLines().get(1), containsString("Kalphite Lair"));
			assertThat(s.panelText(), not(containsString("No reachable location")));
			s.stop();
		}
	}

	/**
	 * A maxed main on a normal account: Krystilia's revenants must be killed in the Wilderness, so the plugin sends
	 * them there even with "Wilderness locations" off; Duradel's black dragons with the option off are never sent
	 * into the Wilderness.
	 */
	@Test
	public void wildernessRulesFollowTheMaster() throws Exception
	{
		try (GameSession s = new GameSession().start())
		{
			assertFalse("default", s.config().wilderness());
			s.login(Archetypes.maxedMain(), "maxed");
			s.openBank();
			s.assign("Revenants", 30, Masters.KRYSTILIA);
			assertTrue(s.advice().get().getLocation().get().getChosen().get().getLocation().isWilderness());
			assertThat(s.overlayLines().get(1), containsString("Revenant Caves"));

			s.finishTask();
			s.assign("Black Dragons", 30, Masters.DURADEL);
			assertFalse("Wilderness off: never a Wilderness spot", s.advice().get().getLocation().get().getChosen().get()
				.getLocation().isWilderness());
			assertThat("dragonfire needs explaining", s.panelText(), containsString("Dragonfire protection"));
			s.stop();
		}
	}

	/**
	 * A maxed main switches on bursting for dust devils, then forces ironman mode on in the config: the barrage
	 * suggestion and its runes disappear again.
	 */
	@Test
	public void burstingAndIronmanModeFromTheConfig() throws Exception
	{
		try (GameSession s = new GameSession().start())
		{
			s.login(Archetypes.maxedMain(), "maxed");
			s.openBank();
			s.assign("Dust Devils", 120, Masters.DURADEL);
			assertFalse("bursting is off by default", s.advice().get().getLocation().get().isBurstSuggested());

			s.configure(c -> when(c.bursting()).thenReturn(true));
			TaskAdvice bursting = s.advice().get();
			assertTrue("Catacombs dust devils are good for bursting", bursting.getLocation().get().isBurstSuggested());
			assertThat(s.panelText().toLowerCase(Locale.ROOT), containsString("burst"));

			s.configure(c -> when(c.ironmanMode()).thenReturn(IronmanMode.ON));
			assertTrue(s.advice().get().isIronman());
			ironmanNeverSuggestsCannonOrBurst(s);
			s.stop();
		}
	}

	/**
	 * A mid-level main plays with the config: assumed potions raise the DPS shown, overlay lines switch off one by
	 * one, and "Show overlay" off removes the box while the panel keeps working.
	 */
	@Test
	public void configChangesReachOverlayAndPanel() throws Exception
	{
		try (GameSession s = new GameSession().start())
		{
			s.login(Archetypes.midMain(), "mid-main");
			s.openBank();
			s.assign("Lesser Demons", 60, Masters.VANNAKA);
			double before = meleeDps(s);
			assertTrue(s.overlayLine(OverlayLine.Kind.ATTACKS).isPresent());

			s.configure(c -> when(c.meleeBoost()).thenReturn(MeleeBoost.SUPER));
			double after = meleeDps(s);
			assertTrue("a super combat potion raises melee DPS: " + before + " -> " + after, after > before);
			assertThat(s.panelText(), containsString("DPS assumes Super combat."));

			s.configure(c -> when(c.overlayAttacks()).thenReturn(false));
			assertFalse(s.overlayLine(OverlayLine.Kind.ATTACKS).isPresent());
			assertTrue("other lines stay", s.overlayLine(OverlayLine.Kind.WEAPON).isPresent());

			assertTrue(s.overlayRegistered());
			s.configure(c -> when(c.showOverlay()).thenReturn(false));
			assertFalse("overlay removed", s.overlayRegistered());
			s.kill(5);
			assertThat("the panel still follows the task", s.panelText(), containsString("55 left"));
			s.stop();
		}
	}

	/**
	 * Two accounts on one client. The main's bank is remembered across a relog; the ironman logging in afterwards
	 * sees neither the main's task nor its bank.
	 */
	@Test
	public void twoAccountsShareNothingAndTheBankSurvivesARelog() throws Exception
	{
		try (GameSession s = new GameSession().start())
		{
			s.login(Archetypes.midMain(), "main");
			s.openBank();
			s.assign("Lesser Demons", 60, Masters.VANNAKA);
			s.logout();
			assertEquals(PanelState.Status.LOGGED_OUT, s.shown().getStatus());
			assertTrue(s.overlayLines().isEmpty());

			s.login(Archetypes.midIronman(), "iron");
			assertEquals(PanelState.Status.NO_TASK, s.shown().getStatus());
			assertFalse("the main's bank is not the ironman's", s.shown().getBankScannedAt().isPresent());
			s.logout();

			s.login(Archetypes.midMain(), "main");
			assertTrue("remembered from before the relog", s.shown().getBankScannedAt().isPresent());
			s.assign("Lesser Demons", 60, Masters.VANNAKA);
			assertFalse("no bank prompt for a remembered bank", s.overlayLines().contains("Open your bank once"));
			assertThat(weaponLine(s), containsString("Abyssal whip"));
			s.stop();
		}
	}

	/**
	 * Someone who owns nothing at all (a new account that dropped its starter items) gets birds from Turael. Nothing
	 * crashes, the task shows, and the gear section says plainly what is missing instead of inventing a weapon.
	 */
	@Test
	public void anAccountWithNothing() throws Exception
	{
		Archetype nothing = new Archetype("nothing", "owns nothing", PlayerProfile.builder().combatLevel(3).build(),
			OwnedItems.empty());
		try (GameSession s = new GameSession().start())
		{
			s.login(nothing, "nothing");
			s.openBank(new Item[0]);
			s.assign("Birds", 20, Masters.TURAEL);
			List<String> lines = s.overlayLines();
			assertEquals("Birds | 20", lines.get(0));
			assertTrue("a weapon line, warning or advice: " + lines, s.overlayLine(OverlayLine.Kind.WEAPON).isPresent());
			String panel = s.panelText();
			assertThat(panel, containsString("Birds"));
			assertThat(panel, containsString("Bank scanned"));
			s.finishTask();
			assertTrue(s.overlayLines().isEmpty());
			s.stop();
		}
	}

	private static double meleeDps(GameSession s) throws Exception
	{
		return s.advice().get().getGear().get().getResult().forStyle(CombatStyle.MELEE).get().getDps().getDps();
	}

	private static String weaponLine(GameSession s)
	{
		return s.overlayLine(OverlayLine.Kind.WEAPON).map(OverlayLine::getText).orElse("");
	}

	private static void ironmanNeverSuggestsCannonOrBurst(GameSession s) throws Exception
	{
		TaskAdvice a = s.advice().get();
		a.getLocation().ifPresent(l -> assertFalse(l.isCannonSuggested() || l.isBurstSuggested()));
		a.getGear().flatMap(g -> g.best()).flatMap(b -> b.getLoadout().getSpell())
			.ifPresent(sp -> assertFalse(sp.getName(), sp.isMultiTarget()));
		for (InventoryItem i : a.getInventory())
		{
			assertFalse(i.getLabel(), i.getCategory() == InventoryItem.Category.CANNON
				|| i.getCategory() == InventoryItem.Category.BURST);
		}
		String panel = s.panelText().toLowerCase(Locale.ROOT);
		assertThat(panel, not(containsString("barrage")));
		assertThat(panel, not(containsString("burst")));
	}
}
