package com.slayercompanion.ui.overlay;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceWarning;
import com.slayercompanion.advice.GearAdvice;
import com.slayercompanion.advice.LocationChoice;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.advice.TaskItemStatus;
import com.slayercompanion.advice.ThreatSummary;
import com.slayercompanion.advice.WeaknessSummary;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.Element;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.Monster;
import com.slayercompanion.data.Spell;
import com.slayercompanion.gear.StyleLoadout;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.location.RouteOption;
import com.slayercompanion.ui.overlay.OverlayLine.Icon;
import com.slayercompanion.ui.overlay.OverlayLine.Kind;
import com.slayercompanion.ui.overlay.OverlayLine.Part;
import com.slayercompanion.ui.overlay.OverlayLine.Tone;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Turns a {@link TaskAdvice} into at most {@link #MAX_LINES} overlay lines (layout in docs/DESIGN.md). Pure: no
 * client, no fonts; widths are handled when drawing.
 *
 * <p>Nothing here suggests a prayer: attack styles and poison are shown as facts only (Jagex's third-party client
 * guidelines, docs/research/plugin-hub-rules.md).
 */
public final class OverlayModel
{
	public static final int MAX_LINES = 6;

	static final String LABEL_ATTACKS = "Attacks";
	static final String LABEL_WEAK = "Weak";
	static final String LABEL_USE = "Use";
	/** Separates the parts of one value; the RuneScape fonts have the middle dot. */
	static final String SEP = " · ";

	private OverlayModel()
	{
	}

	/**
	 * @param visible the switchable kinds to show; TASK and NOTE lines are always shown, and so is the red line
	 *                that replaces the weapon (a missing mandatory item must not be hidden by a display option)
	 */
	public static ImmutableList<OverlayLine> lines(TaskAdvice advice, Set<Kind> visible)
	{
		List<OverlayLine> out = new ArrayList<>();
		out.add(OverlayLine.of(Kind.TASK, advice.getHeader().getTaskName(), Tone.PRIMARY)
			.withRight(Integer.toString(advice.getHeader().getRemaining()), Tone.PRIMARY));

		if (!advice.isKnownTask())
		{
			out.add(OverlayLine.of(Kind.NOTE, "No data for this task yet", Tone.DIM));
			return ImmutableList.copyOf(out);
		}
		if (advice.hasWarning(AdviceWarning.Kind.NO_MONSTER))
		{
			out.add(OverlayLine.of(Kind.NOTE, "No monster data for this task", Tone.DIM));
			return ImmutableList.copyOf(out);
		}

		if (visible.contains(Kind.LOCATION))
		{
			out.addAll(location(advice, visible.contains(Kind.ROUTE)));
		}
		if (visible.contains(Kind.ATTACKS))
		{
			advice.getThreat().ifPresent(t -> out.add(attacks(t)));
		}
		if (visible.contains(Kind.WEAKNESS))
		{
			advice.getWeakness().filter(WeaknessSummary::hasAny).ifPresent(w -> out.add(weakness(w)));
		}
		weaponOrWarning(advice, visible.contains(Kind.WEAPON)).ifPresent(out::add);
		if (advice.hasWarning(AdviceWarning.Kind.BANK_NEVER_SCANNED))
		{
			// Plain white, not a colour of its own: the gold accent stays the only highlight, red stays for warnings.
			out.add(OverlayLine.of(Kind.NOTE, "Open your bank once", Tone.PRIMARY));
		}
		return ImmutableList.copyOf(fit(out));
	}

	/** Drops the least important lines (weakness, then route) until the overlay is short enough. */
	private static List<OverlayLine> fit(List<OverlayLine> lines)
	{
		for (Kind drop : new Kind[]{Kind.WEAKNESS, Kind.ROUTE})
		{
			if (lines.size() <= MAX_LINES)
			{
				break;
			}
			lines.removeIf(l -> l.getKind() == drop);
		}
		return lines;
	}

	private static List<OverlayLine> location(TaskAdvice advice, boolean showRoute)
	{
		List<OverlayLine> out = new ArrayList<>();
		Optional<LocationChoice> choice = advice.getLocation();
		Optional<LocationOption> chosen = choice.flatMap(LocationChoice::getChosen);
		if (!chosen.isPresent())
		{
			out.add(OverlayLine.of(Kind.LOCATION, advice.hasWarning(AdviceWarning.Kind.NO_LOCATION)
				? "No reachable location" : "Location unknown", Tone.DIM));
			return out;
		}
		Optional<RouteOption> route = choice.get().getRoute();
		OverlayLine line = OverlayLine.of(Kind.LOCATION, chosen.get().getLocation().getName(), Tone.PRIMARY);
		if (route.isPresent() && route.get().isTimed())
		{
			line = line.withRight(travelTime(route.get()), Tone.DIM);
		}
		else if (chosen.get().getReach() == LocationOption.Reach.UNCERTAIN)
		{
			line = line.withRight("?", Tone.DIM);
		}
		out.add(line);
		if (showRoute)
		{
			out.add(OverlayLine.of(Kind.ROUTE, route.map(r -> r.getMethod().getName())
				.orElse("No listed teleport you can use"), Tone.DIM).indent());
		}
		return out;
	}

	/**
	 * "~45s" or "~1m 05s"; a trailing "+" when the walk inside a dungeon is not part of the estimate (no wiki
	 * coordinates there).
	 */
	public static String travelTime(RouteOption route)
	{
		return "~" + duration(route.totalSeconds()) + (route.isEstimateComplete() ? "" : "+");
	}

	/** "45s" or "1m 05s". */
	public static String duration(double totalSeconds)
	{
		long seconds = Math.round(totalSeconds);
		return seconds < 60 ? seconds + "s" : String.format(Locale.ROOT, "%dm %02ds", seconds / 60, seconds % 60);
	}

	private static OverlayLine attacks(ThreatSummary threat)
	{
		OverlayLine line;
		if (threat.getAttackStyles().isEmpty())
		{
			line = OverlayLine.labelled(Kind.ATTACKS, LABEL_ATTACKS, "unknown", Tone.PRIMARY);
		}
		else
		{
			line = OverlayLine.list(Kind.ATTACKS, LABEL_ATTACKS, grouped(threat.getAttackStyles()), Tone.PRIMARY);
		}
		switch (threat.getPoison())
		{
			case POISON:
				return line.withIcon(Icon.POISON);
			case VENOM:
				return line.withIcon(Icon.VENOM);
			case DISEASE:
				return line.withIcon(Icon.DISEASE);
			case UNKNOWN:
				return line.withRight("poison ?", Tone.DIM);
			default:
				return line;
		}
	}

	/**
	 * The icon for a wiki attack style or defence type name. Only plain melee, stab, slash, crush, ranged and
	 * magic get one; mixed or special styles ("Magical melee", "Dragonfire", "Typeless") stay text only, because
	 * any icon would claim a type the wiki does not state.
	 */
	static Icon styleIcon(String name)
	{
		// "Magic (special)", "Melee (Crush?)", "Ranged (light)": the word before the note decides.
		String base = name.replaceAll("\\s*\\(.*\\)\\s*$", "").trim().toLowerCase(Locale.ROOT);
		switch (base)
		{
			case "melee":
				return Icon.MELEE;
			case "stab":
				return Icon.STAB;
			case "slash":
				return Icon.SLASH;
			case "crush":
				return Icon.CRUSH;
			case "ranged":
				return Icon.RANGED;
			case "magic":
				return Icon.MAGIC;
			default:
				return Icon.NONE;
		}
	}

	/**
	 * One part per icon, in order of first appearance: names sharing an icon ("Ranged (light)", "Ranged (heavy)")
	 * get it once in front of all of them. Names without an icon stay parts of their own.
	 */
	static List<Part> grouped(List<String> names)
	{
		Map<Icon, Integer> slot = new EnumMap<>(Icon.class);
		List<Icon> icons = new ArrayList<>();
		List<List<String>> texts = new ArrayList<>();
		for (String name : names)
		{
			Icon icon = styleIcon(name);
			Integer at = icon == Icon.NONE ? null : slot.get(icon);
			if (at == null)
			{
				if (icon != Icon.NONE)
				{
					slot.put(icon, icons.size());
				}
				icons.add(icon);
				texts.add(new ArrayList<>());
				at = icons.size() - 1;
			}
			texts.get(at).add(name);
		}
		List<Part> parts = new ArrayList<>();
		for (int i = 0; i < icons.size(); i++)
		{
			parts.add(new Part(icons.get(i), String.join(OverlayLine.LIST_SEP, texts.get(i))));
		}
		return parts;
	}

	static Icon elementIcon(Element element)
	{
		switch (element)
		{
			case FIRE:
				return Icon.FIRE;
			case WATER:
				return Icon.WATER;
			case EARTH:
				return Icon.EARTH;
			default:
				return Icon.AIR;
		}
	}

	private static OverlayLine weakness(WeaknessSummary w)
	{
		// The elemental weakness goes right-aligned so a long list of weak defence types cannot push it out.
		if (!w.isMeaningful())
		{
			// hasAny() holds, so there is an elemental weakness.
			Monster.Weakness e = w.getElemental().get();
			return OverlayLine.list(Kind.WEAKNESS, LABEL_WEAK,
				ImmutableList.of(new Part(elementIcon(e.getElement()), elemental(e))), Tone.PRIMARY);
		}
		OverlayLine line = OverlayLine.list(Kind.WEAKNESS, LABEL_WEAK, grouped(w.weakestNames()), Tone.PRIMARY);
		return w.getElemental().map(e -> line.withRight(elementIcon(e.getElement()), elemental(e), Tone.PRIMARY))
			.orElse(line);
	}

	public static String elemental(Monster.Weakness e)
	{
		return capitalise(e.getElement().name()) + " " + e.getPercent() + "%";
	}

	private static Optional<OverlayLine> weaponOrWarning(TaskAdvice advice, boolean showWeapon)
	{
		List<TaskItemStatus> missing = advice.getTaskItems().stream().filter(TaskItemStatus::isMissing)
			.collect(Collectors.toList());
		if (!missing.isEmpty())
		{
			String more = missing.size() > 1 ? " +" + (missing.size() - 1) : "";
			return Optional.of(OverlayLine.of(Kind.WEAPON, "Missing " + missing.get(0).getItem().getLabel(),
				Tone.WARNING).withRight(more, Tone.WARNING));
		}
		if (advice.hasWarning(AdviceWarning.Kind.NO_LOADOUT))
		{
			return Optional.of(OverlayLine.of(Kind.WEAPON, "Nothing you own can damage it", Tone.WARNING));
		}
		if (!showWeapon)
		{
			return Optional.empty();
		}
		return advice.getGear().flatMap(GearAdvice::best)
			.map(best -> OverlayLine.labelled(Kind.WEAPON, LABEL_USE, weapon(best), Tone.ACCENT));
	}

	/** "Abyssal whip · Melee", or the spell instead of the style when one is cast. */
	public static String weapon(StyleLoadout best)
	{
		String weapon = best.getLoadout().weapon().map(EquipmentItem::getName).orElse("Unarmed");
		String how = best.getLoadout().getSpell().map(Spell::getName)
			.orElseGet(() -> styleName(best.getDps().getCombatStyle()));
		return weapon + SEP + how;
	}

	private static String styleName(CombatStyle style)
	{
		return capitalise(style.name());
	}

	private static String capitalise(String enumName)
	{
		return enumName.charAt(0) + enumName.substring(1).toLowerCase(Locale.ROOT);
	}
}
