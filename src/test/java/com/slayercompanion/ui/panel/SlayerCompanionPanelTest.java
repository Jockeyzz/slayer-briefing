package com.slayercompanion.ui.panel;

import static com.slayercompanion.ui.panel.PanelTestSupport.onEdt;
import static com.slayercompanion.ui.panel.PanelTestSupport.text;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.GearAdvice;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.advice.TaskHeader;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.gear.GearResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class SlayerCompanionPanelTest
{
	private static final String VERSION = PanelModel.dataVersion(TestGameData.get().getVersion());

	@Test
	public void everySweepAdviceBuildsWithItsLabels() throws Exception
	{
		GameData data = TestGameData.get();
		AdviceService service = new AdviceService(data);
		StubItemIcons icons = new StubItemIcons();
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(icons, PanelStates.ZONE));
		int checked = 0;
		for (Archetype archetype : Archetypes.all())
		{
			List<TaskAdvice> advices = new ArrayList<>();
			for (SlayerTaskDef def : AdviceFixtures.holdableTasks(data))
			{
				advices.add(service.build(AdviceFixtures.assigned(def), archetype.getProfile(), archetype.getItems(),
					AdviceOptions.DEFAULTS));
			}
			for (TaskAdvice advice : advices)
			{
				String shown = onEdt(() ->
				{
					panel.update(PanelStates.ready(advice, VERSION));
					return text(panel);
				});
				String where = archetype.getName() + " / " + advice.getHeader().getTaskName() + ":\n" + shown;
				assertTrue(where, shown.contains(advice.getHeader().getTaskName().split(" ")[0]));
				assertTrue(where, shown.contains(advice.getHeader().getRemaining() + " left"));
				assertTrue(where, shown.contains("Bank scanned"));
				if (advice.getThreat().isPresent())
				{
					assertTrue(where, shown.contains("Threat") && shown.contains("Attacks"));
				}
				if (advice.getGear().isPresent())
				{
					assertTrue(where, shown.contains("Recommended gear"));
					assertTrue(where, shown.contains("DPS assumes"));
				}
				if (advice.getLocation().isPresent())
				{
					assertTrue(where, shown.contains("Location"));
				}
				if (!advice.getInventory().isEmpty())
				{
					assertTrue(where, shown.contains("Bring") && shown.contains(advice.getInventory().get(0)
						.getLabel().split(" ")[0]));
				}
				advice.getTaskItems().stream().filter(t -> t.isMissing()).findFirst()
					.ifPresent(t -> assertTrue(where, shown.contains("Missing")));
				String lower = shown.toLowerCase(Locale.ROOT);
				// Jagex third-party rules: never which prayer to use. "potions or prayers" is the DPS assumption line.
				assertFalse(where, lower.contains("protect from"));
				assertFalse(where, lower.replace("potions or prayers", "").contains("prayer"));
				checked++;
			}
		}
		assertTrue(checked > 500);
	}

	@Test
	public void namedStatesShowTheirLabels() throws Exception
	{
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		String[][] expected = {
			{"logged-out", "Not logged in"},
			{"no-task", "No slayer task"},
			{"no-task-no-bank", PanelModel.BANK_PROMPT_TITLE},
			{"computing", "Working out your task..."},
			{"bank-never-scanned", PanelModel.BANK_PROMPT_TITLE},
			{"bank-never-scanned", "never"},
			{"mandatory-missing", "Missing Facemask"},
			{"mandatory-missing", "Required, not owned."},
			{"unknown-task", "No data for this task yet"},
			{"no-route", "No listed teleport you can use"},
			{"poisonous", "Poisonous"},
			{"venomous", "Venomous"},
			{"no-weakness", "no clear weak spot"},
			{"normal", "8 Dec 2026, 14:03"},
		};
		for (String[] e : expected)
		{
			PanelState state = PanelStates.byName(e[0]).get().getState();
			String shown = onEdt(() ->
			{
				panel.update(state);
				return text(panel);
			});
			assertTrue(e[0] + " should show '" + e[1] + "':\n" + shown, shown.contains(e[1]));
		}
		PanelState loggedOut = PanelStates.byName("logged-out").get().getState();
		String shown = onEdt(() ->
		{
			panel.update(loggedOut);
			return text(panel);
		});
		assertFalse("no bank time while logged out", shown.contains("Bank scanned"));
		assertFalse("no bank prompt while logged out", shown.contains(PanelModel.BANK_PROMPT_TITLE));
	}

	@Test
	public void showPathButtonFollowsTheOptionAndTheTargets() throws Exception
	{
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		List<String> clicked = new ArrayList<>();
		panel.setShowPathListener((a, id) -> clicked.add(id));
		PanelState state = PanelStates.all().stream().map(PanelStates.Named::getState)
			.filter(s -> s.getAdvice().flatMap(TaskAdvice::defaultPathLocation).isPresent()).findFirst().get();
		TaskAdvice advice = state.getAdvice().get();

		onEdt(() -> panel.update(state));
		JButton button = onEdt(() -> panel.locationSection().pathButton());
		assertEquals(LocationSection.SHOW_PATH, button.getText());
		assertTrue(button.getToolTipText().contains("Shortest Path plugin"));
		onEdt(() -> button.doClick());
		assertEquals("the chosen location", List.of(advice.defaultPathLocation().get()), clicked);

		onEdt(() -> panel.update(state.toBuilder().pathButton(false).build()));
		assertEquals("option off", null, onEdt(() -> panel.locationSection().pathButton()));
		assertEquals("option off", List.of(), onEdt(() -> panel.locationSection().otherPathButtons()));
		onEdt(() -> panel.update(state.toBuilder().advice(Optional.of(advice.toBuilder()
			.pathTargets(com.google.common.collect.ImmutableList.of()).build())).build()));
		assertEquals("no targets", null, onEdt(() -> panel.locationSection().pathButton()));
		assertTrue("says why there is no button", onEdt(() -> text(panel)).replace("\n", " ").contains(LocationSection.NO_SPOT));
	}

	@Test
	public void everyOtherPlaceWithSpotsHasItsOwnPathButton() throws Exception
	{
		// Path to another listed place, not only the chosen one.
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		List<String> clicked = new ArrayList<>();
		panel.setShowPathListener((a, id) -> clicked.add(id));
		PanelState state = PanelStates.all().stream().map(PanelStates.Named::getState)
			.filter(s -> s.getAdvice().map(a -> !otherPlacesWithSpots(a).isEmpty()).orElse(false)).findFirst().get();
		List<String> others = otherPlacesWithSpots(state.getAdvice().get());

		onEdt(() -> panel.update(state));
		List<JButton> buttons = onEdt(() -> new ArrayList<>(panel.locationSection().otherPathButtons()));
		assertEquals(others.size(), buttons.size());
		for (JButton b : buttons)
		{
			assertEquals(LocationSection.PATH_HERE, b.getText());
			onEdt(() -> b.doClick());
		}
		assertEquals(others, clicked);

		// a listed place without a mapped spot says so instead of silently having no button.
		String other = state.getAdvice().get().getLocation().get().alternatives().get(0).getLocation().getId();
		TaskAdvice without = state.getAdvice().get().toBuilder().pathTargets(state.getAdvice().get().getPathTargets()
			.stream().filter(t -> !t.getLocationId().equals(other)).collect(ImmutableList.toImmutableList())).build();
		onEdt(() -> panel.update(state.toBuilder().advice(Optional.of(without)).build()));
		assertEquals(others.size() - 1, (int) onEdt(() -> panel.locationSection().otherPathButtons().size()));
		onEdt(() -> PanelSnapshots.expandAll(panel));
		assertTrue(onEdt(() -> text(panel)).replace("\n", " ").contains(LocationSection.NO_SPOT));
	}

	/** Ids of the "Other places" entries that have path targets, in panel order. */
	private static List<String> otherPlacesWithSpots(TaskAdvice a)
	{
		return a.getLocation().map(c -> c.alternatives().stream().map(o -> o.getLocation().getId())
			.filter(id -> !a.pathTargets(id).isEmpty()).collect(java.util.stream.Collectors.toList()))
			.orElse(List.of());
	}

	@Test
	public void overlayBoxReportsClicksAndFollowsTheConfig() throws Exception
	{
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		List<Boolean> clicks = new ArrayList<>();
		panel.setOverlayToggleListener(clicks::add);
		panel.setOverlayShown(true);
		onEdt(() -> panel.overlayToggleBox().doClick());
		assertEquals(List.of(false), clicks);
		// The box shows the config, which the plugin sets back after a click (or any other change).
		panel.setOverlayShown(true);
		assertTrue(onEdt(() -> panel.overlayToggleBox().isSelected()));
		panel.setOverlayShown(false);
		assertFalse(onEdt(() -> panel.overlayToggleBox().isSelected()));
	}

	@Test
	public void rapidPostsEndInTheLastState() throws Exception
	{
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		TaskAdvice advice = PanelStates.byName("normal").get().getState().getAdvice().get();
		List<PanelState> states = new ArrayList<>();
		for (int i = 0; i < 100; i++)
		{
			TaskAdvice changed = advice.toBuilder().header(withRemaining(advice, 200 - i)).build();
			states.add(PanelStates.ready(changed, VERSION));
		}
		Thread poster = new Thread(() -> states.forEach(panel::post), "poster");
		poster.start();
		poster.join(TimeUnit.SECONDS.toMillis(10));
		// Anything queued by the poster runs before this.
		String shown = onEdt(() -> text(panel));
		assertEquals(states.get(99), onEdt(panel::getShown));
		assertTrue(shown, shown.contains("101 left"));

		// The same 100 states applied one by one on the EDT.
		onEdt(() -> states.forEach(panel::update));
		assertEquals(states.get(99), onEdt(panel::getShown));
	}

	@Test
	public void aCountChangeRebuildsOnlyTheHeader() throws Exception
	{
		StubItemIcons icons = new StubItemIcons();
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(icons, PanelStates.ZONE));
		TaskAdvice advice = PanelStates.byName("normal").get().getState().getAdvice().get();
		onEdt(() -> panel.update(PanelStates.ready(advice, VERSION)));
		int before = icons.getApplied();
		assertTrue(before > 0);
		onEdt(() -> panel.update(PanelStates.ready(advice.toBuilder().header(withRemaining(advice, 7)).build(),
			VERSION)));
		assertEquals("gear and inventory icons not requested again", before, icons.getApplied());
		assertTrue(onEdt(() -> text(panel)).contains("7 left"));
	}

	@Test
	public void styleChoiceSurvivesUpdatesOfTheSameTaskOnly() throws Exception
	{
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		TaskAdvice advice = PanelStates.byName("normal").get().getState().getAdvice().get();
		CombatStyle best = advice.getGear().get().bestStyle().get();
		CombatStyle other = best == CombatStyle.MELEE ? CombatStyle.RANGED : CombatStyle.MELEE;
		onEdt(() -> panel.update(PanelStates.ready(advice, VERSION)));
		assertEquals(Optional.of(best), onEdt(() -> panel.gearSection().getSelected()));

		onEdt(() -> panel.gearSection().select(other));
		// Same task, changed gear advice: the section rebuilds and must keep the player's tab.
		GearAdvice g = advice.getGear().get();
		TaskAdvice changed = advice.toBuilder().header(withRemaining(advice, 5))
			.gear(Optional.of(new GearAdvice(g.getResult(), g.getAssumptions(), !g.isOnTask()))).build();
		onEdt(() -> panel.update(PanelStates.ready(changed, VERSION)));
		assertEquals(Optional.of(other), onEdt(() -> panel.gearSection().getSelected()));

		TaskAdvice next = PanelStates.byName("poisonous").get().getState().getAdvice().get();
		onEdt(() -> panel.update(PanelStates.ready(next, VERSION)));
		assertEquals(next.getGear().get().bestStyle(), onEdt(() -> panel.gearSection().getSelected()));
	}

	/** Scenario: opening the bank made Magic the best style, but the panel kept showing the melee tab. */
	@Test
	public void untouchedTabFollowsTheBestStyleWithinATask() throws Exception
	{
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		TaskAdvice advice = PanelStates.byName("normal").get().getState().getAdvice().get();
		GearAdvice g = advice.getGear().get();
		CombatStyle best = g.bestStyle().get();
		CombatStyle other = g.getResult().getByStyle().keySet().stream().filter(s -> s != best).findFirst().get();
		onEdt(() -> panel.update(PanelStates.ready(advice, VERSION)));
		assertEquals(Optional.of(best), onEdt(() -> panel.gearSection().getSelected()));

		GearResult r = g.getResult();
		TaskAdvice newBest = advice.toBuilder().header(withRemaining(advice, 5)).gear(Optional.of(new GearAdvice(
			new GearResult(r.getByStyle(), r.forStyle(other), r.getExcluded(), r.getUnmetRequirements(), r.getNotes()),
			g.getAssumptions(), g.isOnTask()))).build();
		onEdt(() -> panel.update(PanelStates.ready(newBest, VERSION)));
		assertEquals(Optional.of(other), onEdt(() -> panel.gearSection().getSelected()));
	}

	@Test
	public void updateOffTheEdtFails() throws Exception
	{
		SlayerCompanionPanel panel = onEdt(() -> new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE));
		assertFalse(SwingUtilities.isEventDispatchThread());
		try
		{
			panel.update(PanelStates.byName("no-task").get().getState());
			fail("expected the EDT assertion (tests run with -ea)");
		}
		catch (AssertionError expected)
		{
			assertTrue(expected.getMessage().contains("EDT"));
		}
	}

	private static TaskHeader withRemaining(TaskAdvice advice, int remaining)
	{
		TaskHeader h = advice.getHeader();
		return new TaskHeader(h.getTask(), h.getTaskName(), remaining, h.getInitialAmount(),
			h.getMaster(), h.getMasterName(), h.getKonarArea(), h.isBoss(), h.getSlayerLevel(),
			h.getMonsterCombatLevel());
	}
}
