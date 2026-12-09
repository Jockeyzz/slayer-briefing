package com.slayercompanion.ui.panel;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceWarning;
import com.slayercompanion.advice.LocationChoice;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.Location;
import com.slayercompanion.data.TriState;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.location.RouteOption;
import com.slayercompanion.ui.overlay.OverlayModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import lombok.Value;

/** Where to go and how: the chosen place in full, other reachable places and the ones out of reach. */
class LocationSection extends Section<LocationSection.Part>
{
	private static final int LABEL_WIDTH = ThreatSection.LABEL_WIDTH;
	private static final int VALUE_WIDTH = PanelUi.WIDTH - LABEL_WIDTH - 4;
	private static final int INDENT = 8;

	@Value
	static class Part
	{
		Optional<LocationChoice> choice;
		/** NO_LOCATION / NO_ROUTE / LOCATION_UNCERTAIN warnings of the advice. */
		ImmutableList<AdviceWarning> warnings;
		/** The advice the path buttons path to; empty hides them all (option off). */
		Optional<TaskAdvice> pathAdvice;
	}

	static final String SHOW_PATH = "Show path";
	static final String PATH_HERE = "Path here";
	/**
	 * Shown instead of a path button for a place with no spot Shortest Path can lead to (none on a wiki map, or
	 * none it has a way into), so a missing button is not a mystery.
	 */
	static final String NO_SPOT = "No spot Shortest Path can reach";
	static final String SHOW_PATH_TIP = "Draws a path to the nearest spot of this place with Shortest Path. Needs the "
		+ "Shortest Path plugin (Plugin Hub); without it this button does nothing.";

	/** Called with the advice and the id of the location to path to. */
	private final BiConsumer<TaskAdvice, String> onShowPath;
	private JButton pathButton;
	private final List<JButton> otherPathButtons = new ArrayList<>();

	LocationSection(BiConsumer<TaskAdvice, String> onShowPath)
	{
		this.onShowPath = onShowPath;
	}

	@Override
	protected void build(Part p)
	{
		Optional<LocationOption> chosen = p.getChoice().flatMap(LocationChoice::getChosen);
		Optional<RouteOption> route = p.getChoice().flatMap(LocationChoice::getRoute);
		JLabel time = PanelUi.label(route.filter(RouteOption::isTimed).map(OverlayModel::travelTime).orElse(""),
			PanelUi.small(), PanelUi.DIM);
		add(PanelUi.row(PanelUi.title("Location"), time));
		if (!chosen.isPresent())
		{
			add(PanelUi.wrapped("No reachable location.", PanelUi.small(), PanelUi.WARNING, PanelUi.WIDTH));
			warning(p, AdviceWarning.Kind.NO_LOCATION);
		}
		else
		{
			chosen(chosen.get(), route, p.getChoice().get());
		}
		pathButton = null;
		otherPathButtons.clear();
		if (chosen.isPresent() && p.getPathAdvice().isPresent())
		{
			TaskAdvice a = p.getPathAdvice().get();
			Optional<String> id = a.defaultPathLocation();
			if (id.isPresent())
			{
				pathButton = pathButton(SHOW_PATH, a, id.get());
				add(buttonRow(pathButton, 0));
			}
			else
			{
				add(fact("Path", NO_SPOT, PanelUi.DIM));
			}
		}
		p.getChoice().ifPresent(c -> others(c, p.getPathAdvice()));
	}

	private void chosen(LocationOption option, Optional<RouteOption> route, LocationChoice choice)
	{
		Location loc = option.getLocation();
		JComponent name = PanelUi.wrapped(loc.getName(), PanelUi.regular(), PanelUi.HEADING, PanelUi.WIDTH);
		name.setToolTipText(loc.getSource());
		add(name);
		if (route.isPresent())
		{
			RouteOption r = route.get();
			add(fact("Route", r.getMethod().getName(), PanelUi.TEXT));
			add(fact(r.isWalk() ? "Start" : "Arrive", r.getMethod().getDestination(), PanelUi.TEXT));
			if (r.isTimed())
			{
				add(fact("Time", r.isEstimateComplete() ? OverlayModel.travelTime(r)
					: "~" + OverlayModel.duration(r.totalSeconds()) + " plus the walk inside (not estimated)",
					PanelUi.TEXT));
			}
		}
		else
		{
			add(fact("Route", "No listed teleport you can use", PanelUi.DIM));
		}
		List<Requirement> needs = new ArrayList<>(loc.getRequirements());
		route.ifPresent(r -> needs.addAll(r.getMethod().getRequirements()));
		if (!needs.isEmpty())
		{
			add(fact("Needs", RequirementText.all(needs), PanelUi.TEXT));
		}
		add(fact("Area", area(loc), PanelUi.TEXT));
		for (String caveat : choice.getCaveats())
		{
			add(fact("Note", caveat, PanelUi.DIM));
		}
	}

	private JButton pathButton(String text, TaskAdvice advice, String locationId)
	{
		JButton button = new JButton(text);
		button.setFont(PanelUi.small());
		button.setFocusPainted(false);
		button.setToolTipText(SHOW_PATH_TIP);
		button.addActionListener(e -> onShowPath.accept(advice, locationId));
		return button;
	}

	private static JPanel buttonRow(JButton button, int top)
	{
		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(4 - top, 0, 2, 0));
		row.add(button, BorderLayout.WEST);
		return row;
	}

	/** The chosen location's "Show path" button as last built; null when hidden. */
	JButton pathButton()
	{
		return pathButton;
	}

	/** The "Path here" buttons of the other places, as last built. */
	List<JButton> otherPathButtons()
	{
		return otherPathButtons;
	}

	/** "multi-combat, cannon allowed, safespot unknown". */
	static String area(Location loc)
	{
		List<String> out = new ArrayList<>();
		out.add(tri(loc.getMultiCombat(), "multi-combat", "single-combat", "combat type unknown"));
		out.add(tri(loc.getCannon(), "cannon allowed", "no cannon", "cannon unknown"));
		out.add(tri(loc.getSafespot(), "safespot", "no safespot", "safespot unknown"));
		return String.join(", ", out);
	}

	private static String tri(TriState s, String yes, String no, String unknown)
	{
		return s == TriState.YES ? yes : s == TriState.NO ? no : unknown;
	}

	private void others(LocationChoice choice, Optional<TaskAdvice> pathAdvice)
	{
		ImmutableList<LocationOption> alternatives = choice.alternatives();
		if (!alternatives.isEmpty())
		{
			JPanel body = PanelUi.column(PanelUi.ROW_GAP);
			body.setBorder(new EmptyBorder(0, INDENT, 2, 0));
			for (LocationOption o : alternatives)
			{
				String time = o.getBestRoute().filter(RouteOption::isTimed).map(OverlayModel::travelTime).orElse("");
				JLabel t = PanelUi.label(time, PanelUi.small(), PanelUi.DIM);
				body.add(PanelUi.row(PanelUi.wrapped(o.getLocation().getName(), PanelUi.small(), PanelUi.HEADING,
					PanelUi.WIDTH - INDENT - t.getPreferredSize().width - 6), t));
				String via = o.getBestRoute().map(r -> "via " + r.getMethod().getName())
					.orElse(o.getReach() == LocationOption.Reach.UNCERTAIN ? "could not be fully checked" : "");
				if (!via.isEmpty())
				{
					body.add(PanelUi.wrapped(via, PanelUi.small(), PanelUi.DIM, PanelUi.WIDTH - INDENT));
				}
				String id = o.getLocation().getId();
				if (pathAdvice.isPresent() && !pathAdvice.get().pathTargets(id).isEmpty())
				{
					JButton button = pathButton(PATH_HERE, pathAdvice.get(), id);
					otherPathButtons.add(button);
					body.add(buttonRow(button, 2));
				}
				else if (pathAdvice.isPresent())
				{
					body.add(PanelUi.wrapped(NO_SPOT, PanelUi.small(), PanelUi.DIM, PanelUi.WIDTH - INDENT));
				}
			}
			add(new Collapsible("Other places (" + alternatives.size() + ")", body));
		}
		ImmutableList<LocationOption> unreachable = unreachable(choice);
		if (!unreachable.isEmpty())
		{
			JPanel body = PanelUi.column(PanelUi.ROW_GAP);
			body.setBorder(new EmptyBorder(0, INDENT, 2, 0));
			for (LocationOption o : unreachable)
			{
				body.add(PanelUi.wrapped(o.getLocation().getName(), PanelUi.small(), PanelUi.HEADING,
					PanelUi.WIDTH - INDENT));
				for (String m : o.getMissing())
				{
					body.add(PanelUi.wrapped(m, PanelUi.small(), PanelUi.DIM, PanelUi.WIDTH - INDENT));
				}
			}
			add(new Collapsible("Out of reach (" + unreachable.size() + ")", body));
		}
	}

	/** Unreachable places other than the chosen one (a NO_ROUTE choice is itself an unreachable option). */
	private static ImmutableList<LocationOption> unreachable(LocationChoice choice)
	{
		ImmutableList.Builder<LocationOption> out = ImmutableList.builder();
		for (LocationOption o : choice.getAdvice().getUnreachable())
		{
			if (!choice.getChosen().isPresent() || o != choice.getChosen().get())
			{
				out.add(o);
			}
		}
		return out.build();
	}

	private void warning(Part p, AdviceWarning.Kind kind)
	{
		p.getWarnings().stream().filter(w -> w.getKind() == kind).findFirst()
			.ifPresent(w -> add(PanelUi.wrapped(w.getText(), PanelUi.small(), PanelUi.DIM, PanelUi.WIDTH)));
	}

	private static JPanel fact(String label, String value, Color colour)
	{
		return PanelUi.fact(label, PanelUi.wrapped(value, PanelUi.small(), colour, VALUE_WIDTH), LABEL_WIDTH);
	}
}
