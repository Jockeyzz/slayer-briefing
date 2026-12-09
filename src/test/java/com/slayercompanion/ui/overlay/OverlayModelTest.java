package com.slayercompanion.ui.overlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.ui.overlay.OverlayLine.Icon;
import com.slayercompanion.ui.overlay.OverlayLine.Kind;
import com.slayercompanion.ui.overlay.OverlayLine.Tone;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.BeforeClass;
import org.junit.Test;

/** Which lines each DESIGN.md state produces (pure: no fonts, no rendering). */
public class OverlayModelTest
{
	private static Map<String, TaskAdvice> states;

	@BeforeClass
	public static void buildStates()
	{
		states = OverlayStates.all().stream()
			.collect(ImmutableMap.toImmutableMap(OverlayStates.State::getName, OverlayStates.State::getAdvice));
	}

	@Test
	public void normalShowsAllSixLines()
	{
		List<OverlayLine> lines = lines("normal");
		assertEquals(List.of(Kind.TASK, Kind.LOCATION, Kind.ROUTE, Kind.ATTACKS, Kind.WEAKNESS, Kind.WEAPON),
			kinds(lines));
		assertEquals("Abyssal Demons", lines.get(0).getText());
		assertEquals("142", lines.get(0).getRight());
		assertEquals("Catacombs of Kourend", lines.get(1).getText());
		assertEquals("Xeric's talisman: Xeric's Heart", lines.get(2).getText());
		assertTrue(lines.get(2).isIndented());
		assertEquals("Stab", lines.get(3).getText());
		assertEquals(Icon.NONE, lines.get(3).getIcon());
		assertEquals(Tone.ACCENT, lines.get(5).getTone());
		assertTrue(lines.get(5).getText().contains(OverlayModel.SEP));
	}

	@Test
	public void routeTimeIsMarkedWhenTheDungeonWalkIsMissing()
	{
		String time = lines("walk-inside").get(1).getRight();
		assertTrue(time, time.matches("~\\d+s\\+"));
	}

	@Test
	public void multiStyleListsEveryStyle()
	{
		assertTrue(line("multi-style", Kind.ATTACKS).getText().split(", ").length >= 2);
	}

	@Test
	public void everyAttackStyleIsOnePartWithItsIcon()
	{
		for (OverlayStates.State state : OverlayStates.all())
		{
			state.getAdvice().getThreat().filter(t -> !t.getAttackStyles().isEmpty()).ifPresent(t ->
			{
				OverlayLine line = line(state.getName(), Kind.ATTACKS);
				assertEquals(OverlayModel.grouped(t.getAttackStyles()), line.getParts());
				assertEquals(String.join(", ", t.getAttackStyles()).length(), line.getText().length());
			});
		}
		assertEquals(Icon.STAB, line("normal", Kind.ATTACKS).getParts().get(0).getIcon());
	}

	@Test
	public void namesSharingAnIconAreGroupedUnderIt()
	{
		assertEquals(List.of(new OverlayLine.Part(Icon.STAB, "Stab"), new OverlayLine.Part(Icon.RANGED,
			"Ranged (light), Ranged (heavy)"), new OverlayLine.Part(Icon.NONE, "Dragonfire"),
			new OverlayLine.Part(Icon.SLASH, "Slash"), new OverlayLine.Part(Icon.NONE, "Bleed")),
			OverlayModel.grouped(List.of("Stab", "Ranged (light)", "Dragonfire", "Ranged (heavy)", "Slash", "Bleed")));
	}

	@Test
	public void onlyPlainMeleeRangedAndMagicGetAnIcon()
	{
		for (String melee : new String[]{"Melee", "Melee (Crush?)"})
		{
			assertEquals(melee, Icon.MELEE, OverlayModel.styleIcon(melee));
		}
		assertEquals(Icon.STAB, OverlayModel.styleIcon("Stab"));
		assertEquals(Icon.SLASH, OverlayModel.styleIcon("Slash"));
		assertEquals(Icon.CRUSH, OverlayModel.styleIcon("Crush"));
		for (String ranged : new String[]{"Ranged", "Ranged (light)", "Ranged (standard)", "Ranged (heavy)"})
		{
			assertEquals(ranged, Icon.RANGED, OverlayModel.styleIcon(ranged));
		}
		for (String magic : new String[]{"Magic", "Magic (special)", "Magic (Fire Waves)"})
		{
			assertEquals(magic, Icon.MAGIC, OverlayModel.styleIcon(magic));
		}
		for (String other : new String[]{"Dragonfire", "Magical melee", "Magical ranged", "Ranged melee",
			"Ranged magic", "Typeless", "Typeless Ranged", "All", "Bleed", "Icy breath", "Area of effect"})
		{
			assertEquals(other, Icon.NONE, OverlayModel.styleIcon(other));
		}
	}

	@Test
	public void weakTypesAndElementCarryIcons()
	{
		for (OverlayStates.State state : OverlayStates.all())
		{
			// The line may be dropped to keep six lines (bank never scanned).
			Optional<OverlayLine> shown = lines(state.getName()).stream().filter(l -> l.getKind() == Kind.WEAKNESS)
				.findFirst();
			state.getAdvice().getWeakness().filter(w -> w.hasAny() && shown.isPresent()).ifPresent(w ->
			{
				OverlayLine line = shown.get();
				if (w.isMeaningful())
				{
					assertEquals(OverlayModel.grouped(w.weakestNames()), line.getParts());
					assertTrue(state.getName(), line.getParts().stream().allMatch(p -> p.getIcon() != Icon.NONE));
					assertEquals(w.getElemental().map(e -> OverlayModel.elementIcon(e.getElement())).orElse(Icon.NONE),
						line.getRightIcon());
				}
				else
				{
					assertEquals(OverlayModel.elementIcon(w.getElemental().get().getElement()),
						line.getParts().get(0).getIcon());
				}
			});
		}
	}

	@Test
	public void poisonAndVenomGetTheirIcon()
	{
		assertEquals(Icon.POISON, line("poisonous", Kind.ATTACKS).getIcon());
		assertEquals(Icon.VENOM, line("venomous", Kind.ATTACKS).getIcon());
	}

	@Test
	public void noMeaningfulWeaknessOmitsTheLine()
	{
		assertFalse(kinds(lines("no-weakness")).contains(Kind.WEAKNESS));
	}

	@Test
	public void bankNeverScannedAddsTheHint()
	{
		List<OverlayLine> lines = lines("bank-never-scanned");
		OverlayLine last = lines.get(lines.size() - 1);
		assertEquals(Kind.NOTE, last.getKind());
		assertEquals("Open your bank once", last.getText());
		assertFalse(kinds(lines("normal")).contains(Kind.NOTE));
	}

	@Test
	public void missingMandatoryItemReplacesTheWeaponLine()
	{
		OverlayLine weapon = line("mandatory-missing", Kind.WEAPON);
		assertEquals(Tone.WARNING, weapon.getTone());
		assertTrue(weapon.getText(), weapon.getText().startsWith("Missing "));
		assertEquals(0, count(lines("mandatory-missing"), Tone.ACCENT));
	}

	@Test
	public void missingMandatoryItemIsShownEvenWithTheWeaponLineOff()
	{
		List<OverlayLine> lines = OverlayModel.lines(states.get("mandatory-missing"), EnumSet.noneOf(Kind.class));
		assertEquals(List.of(Kind.TASK, Kind.WEAPON), kinds(lines));
	}

	@Test
	public void noRouteSaysSo()
	{
		assertEquals("No listed teleport you can use", line("no-route", Kind.ROUTE).getText());
	}

	@Test
	public void uncertainLocationIsMarked()
	{
		assertEquals("?", line("uncertain", Kind.LOCATION).getRight());
	}

	@Test
	public void unknownTaskShowsHeaderAndNote()
	{
		List<OverlayLine> lines = lines("unknown-task");
		assertEquals(List.of(Kind.TASK, Kind.NOTE), kinds(lines));
		assertEquals("Shiny New Monsters", lines.get(0).getText());
	}

	@Test
	public void everyStateHasAtMostOneAccentAndSixLines()
	{
		for (Map.Entry<String, TaskAdvice> e : states.entrySet())
		{
			List<OverlayLine> lines = OverlayModel.lines(e.getValue(), TaskOverlay.ALL_LINES);
			assertTrue(e.getKey(), lines.size() <= OverlayModel.MAX_LINES);
			assertTrue(e.getKey(), count(lines, Tone.ACCENT) <= 1);
		}
	}

	@Test
	public void eachLineCanBeSwitchedOff()
	{
		TaskAdvice normal = states.get("normal");
		for (Kind kind : TaskOverlay.ALL_LINES)
		{
			EnumSet<Kind> visible = EnumSet.copyOf(TaskOverlay.ALL_LINES);
			visible.remove(kind);
			assertFalse(kind.name(), kinds(OverlayModel.lines(normal, visible)).contains(kind));
		}
		assertEquals(List.of(Kind.TASK), kinds(OverlayModel.lines(normal, EnumSet.noneOf(Kind.class))));
	}

	@Test
	public void sevenCandidateLinesDropTheWeaknessFirst()
	{
		// Bank never scanned + every other line: 7 candidates.
		TaskAdvice advice = states.get("bank-never-scanned");
		assertTrue(advice.getWeakness().get().hasAny());
		List<Kind> kinds = kinds(OverlayModel.lines(advice, TaskOverlay.ALL_LINES));
		assertEquals(List.of(Kind.TASK, Kind.LOCATION, Kind.ROUTE, Kind.ATTACKS, Kind.WEAPON, Kind.NOTE), kinds);
	}

	private static List<OverlayLine> lines(String state)
	{
		return OverlayModel.lines(states.get(state), TaskOverlay.ALL_LINES);
	}

	private static OverlayLine line(String state, Kind kind)
	{
		return lines(state).stream().filter(l -> l.getKind() == kind).findFirst()
			.orElseThrow(() -> new AssertionError(state + " has no " + kind));
	}

	private static List<Kind> kinds(List<OverlayLine> lines)
	{
		return lines.stream().map(OverlayLine::getKind).collect(ImmutableList.toImmutableList());
	}

	private static long count(List<OverlayLine> lines, Tone tone)
	{
		return lines.stream().filter(l -> l.getTone() == tone).collect(Collectors.counting());
	}
}
