package com.slayercompanion.ui.overlay;

import com.google.common.collect.ImmutableList;
import java.util.List;
import java.util.stream.Collectors;
import lombok.NonNull;
import lombok.Value;

/**
 * One overlay line as plain text, before it is fitted to a width. Built off the render path by
 * {@link OverlayModel}; drawn by {@link OverlayLineComponent}.
 */
@Value
public class OverlayLine
{
	/** What a line shows; also the unit the player can switch off. */
	public enum Kind
	{
		/** Task name and remaining count; always shown. */
		TASK,
		LOCATION,
		ROUTE,
		ATTACKS,
		WEAKNESS,
		/** Recommended weapon and style, or the red warning that replaces it. */
		WEAPON,
		/** "Open your bank once" and other notes about the advice itself; not switchable. */
		NOTE,
	}

	/** Colour role; the component maps it to a colour so the palette lives in one place. */
	public enum Tone
	{
		PRIMARY,
		DIM,
		ACCENT,
		WARNING,
	}

	public enum Icon
	{
		NONE,
		POISON,
		VENOM,
		DISEASE,
		/** Melee without a stated type: the Attack skill icon. */
		MELEE,
		/** The combat options tab's icons for a stab sword's Stab, a slash sword's Slash and a mace's Pound. */
		STAB,
		SLASH,
		CRUSH,
		RANGED,
		MAGIC,
		FIRE,
		WATER,
		EARTH,
		AIR,
	}

	/** One item of a list value ("Crush", "Magic"), drawn with its icon in front of the text. */
	@Value
	public static class Part
	{
		@NonNull
		Icon icon;
		@NonNull
		String text;
	}

	/** Joins list parts in {@link #text}; when drawn with icons, parts are separated by space instead. */
	static final String LIST_SEP = ", ";

	@NonNull
	Kind kind;
	/** Short grey label in the label column ("Attacks"), or empty for lines without one. */
	@NonNull
	String label;
	/** The value as plain text; the only part that is shortened when the line is too narrow. */
	@NonNull
	String text;
	/** The value as icon + text parts; one part without an icon for ordinary lines. */
	@NonNull
	ImmutableList<Part> parts;
	@NonNull
	Tone tone;
	/** Right-aligned text (count, travel time), or empty. */
	@NonNull
	String right;
	@NonNull
	Tone rightTone;
	/** Drawn in front of the right-aligned text (elemental weakness). */
	@NonNull
	Icon rightIcon;
	/** Drawn at the right edge, after the right-aligned text (poison). */
	@NonNull
	Icon icon;
	/** Indents the value (the route sits under its location). */
	boolean indented;

	static OverlayLine of(Kind kind, String text, Tone tone)
	{
		return labelled(kind, "", text, tone);
	}

	static OverlayLine labelled(Kind kind, String label, String text, Tone tone)
	{
		return new OverlayLine(kind, label, text, ImmutableList.of(new Part(Icon.NONE, text)), tone, "", Tone.PRIMARY,
			Icon.NONE, Icon.NONE, false);
	}

	/** A list value whose items each carry an icon; {@link #getText()} joins them with {@link #LIST_SEP}. */
	static OverlayLine list(Kind kind, String label, List<Part> parts, Tone tone)
	{
		String text = parts.stream().map(Part::getText).collect(Collectors.joining(LIST_SEP));
		return new OverlayLine(kind, label, text, ImmutableList.copyOf(parts), tone, "", Tone.PRIMARY, Icon.NONE,
			Icon.NONE, false);
	}

	/** True when some part carries an icon, so the value is drawn as parts rather than one text. */
	boolean hasPartIcons()
	{
		return parts.stream().anyMatch(p -> p.getIcon() != Icon.NONE);
	}

	OverlayLine withRight(String right, Tone rightTone)
	{
		return new OverlayLine(kind, label, text, parts, tone, right, rightTone, rightIcon, icon, indented);
	}

	OverlayLine withRight(Icon rightIcon, String right, Tone rightTone)
	{
		return new OverlayLine(kind, label, text, parts, tone, right, rightTone, rightIcon, icon, indented);
	}

	OverlayLine withIcon(Icon icon)
	{
		return new OverlayLine(kind, label, text, parts, tone, right, rightTone, rightIcon, icon, indented);
	}

	OverlayLine indent()
	{
		return new OverlayLine(kind, label, text, parts, tone, right, rightTone, rightIcon, icon, true);
	}
}
