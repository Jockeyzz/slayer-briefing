package com.slayercompanion.ui.overlay;

import com.slayercompanion.ui.overlay.OverlayLine.Icon;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import lombok.Getter;
import net.runelite.client.ui.overlay.components.LayoutableRenderableEntity;
import net.runelite.client.ui.overlay.components.TextComponent;

/**
 * Draws one {@link OverlayLine}: optional grey label, value, right-aligned text and icon. The value is shortened
 * with an ellipsis to the measured width; the fitted text is cached per font and width, so a frame only draws.
 * Text is drawn with RuneLite's {@link TextComponent} so shadows and outlines match the client's other overlays.
 */
class OverlayLineComponent implements LayoutableRenderableEntity
{
	static final Color PRIMARY = Color.WHITE;
	static final Color DIM = new Color(190, 190, 190);
	static final Color LABEL = new Color(160, 160, 160);
	static final Color ACCENT = new Color(255, 200, 40);
	static final Color WARNING = new Color(255, 70, 60);

	private static final String ELLIPSIS = "...";
	private static final int LABEL_GAP = 6;
	private static final int RIGHT_GAP = 6;
	private static final int INDENT = 8;
	private static final int ICON_GAP = 3;
	/** Space between list parts drawn with icons (the icons separate them, so no comma). */
	private static final int PART_GAP = 6;

	@Getter
	private final OverlayLine line;
	private final Map<Icon, BufferedImage> icons;
	private final TextComponent textComponent = new TextComponent();

	@Getter
	private final Rectangle bounds = new Rectangle();
	private final Point preferredLocation = new Point();
	private final Dimension preferredSize = new Dimension();
	private final Dimension size = new Dimension();

	// Layout cache: valid for one font and width.
	private Font cachedFont;
	private int cachedWidth = -1;
	private String fittedText;
	/** What the value draws: icon (or null) and text at an x offset from the value column. */
	private final List<Drawn> drawn = new ArrayList<>();
	private int valueX;
	private int rightX;
	private int rightIconX;
	private int iconX;
	private int cachedTextWidth;
	private int rightEdge;

	private static final class Drawn
	{
		@Nullable
		final BufferedImage image;
		final String text;
		final int x;
		final int textX;

		Drawn(@Nullable BufferedImage image, String text, int x, int textX)
		{
			this.image = image;
			this.text = text;
			this.x = x;
			this.textX = textX;
		}
	}

	/**
	 * @param icons images by icon; an icon without an image (not loaded yet) is left out and its text still drawn
	 */
	OverlayLineComponent(OverlayLine line, Map<Icon, BufferedImage> icons)
	{
		this.line = line;
		this.icons = icons;
	}

	@Override
	public void setPreferredLocation(Point position)
	{
		preferredLocation.setLocation(position);
	}

	@Override
	public void setPreferredSize(Dimension dimension)
	{
		preferredSize.setSize(dimension);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		FontMetrics fm = graphics.getFontMetrics();
		int width = preferredSize.width;
		if (fm.getFont() != cachedFont || width != cachedWidth)
		{
			layout(fm, width);
		}
		int height = fm.getHeight();
		int x = preferredLocation.x;
		// Same baseline rule as RuneLite's LineComponent, so mixed overlays line up.
		int y = preferredLocation.y + height;

		if (!line.getLabel().isEmpty())
		{
			draw(graphics, line.getLabel(), LABEL, x, y);
		}
		Color tone = color(line.getTone());
		for (Drawn d : drawn)
		{
			if (d.image != null)
			{
				drawIcon(graphics, d.image, x + valueX + d.x, y);
			}
			if (!d.text.isEmpty())
			{
				draw(graphics, d.text, tone, x + valueX + d.textX, y);
			}
		}
		BufferedImage rightIcon = image(line.getRightIcon());
		if (rightIcon != null)
		{
			drawIcon(graphics, rightIcon, x + rightIconX, y);
		}
		if (!line.getRight().isEmpty())
		{
			draw(graphics, line.getRight(), color(line.getRightTone()), x + rightX, y);
		}
		BufferedImage icon = image(line.getIcon());
		if (icon != null)
		{
			drawIcon(graphics, icon, x + iconX, y);
		}

		size.setSize(width, height);
		bounds.setLocation(preferredLocation);
		bounds.setSize(size);
		return size;
	}

	/** Width the line needs without shortening; used by tests to prove nothing is drawn past the edge. */
	int drawnWidth()
	{
		return cachedWidth < 0 ? 0 : Math.max(valueX + cachedTextWidth, rightEdge);
	}

	/** The value text as drawn at the last width (after shortening); list parts joined with ", ". */
	String fittedText()
	{
		return fittedText;
	}

	/** True when the value is drawn with its part icons (false when it fell back to plain shortened text). */
	boolean drawsPartIcons()
	{
		return drawn.stream().anyMatch(d -> d.image != null);
	}

	@Nullable
	private BufferedImage image(Icon icon)
	{
		return icon == Icon.NONE ? null : icons.get(icon);
	}

	private void layout(FontMetrics fm, int width)
	{
		cachedFont = fm.getFont();
		cachedWidth = width;

		BufferedImage icon = image(line.getIcon());
		BufferedImage rightIcon = image(line.getRightIcon());
		int rightPart = 0;
		if (icon != null)
		{
			rightPart += icon.getWidth();
		}
		if (!line.getRight().isEmpty())
		{
			rightPart += fm.stringWidth(line.getRight()) + (icon != null ? ICON_GAP : 0);
			if (rightIcon != null)
			{
				rightPart += rightIcon.getWidth() + ICON_GAP;
			}
		}
		iconX = icon == null ? 0 : width - icon.getWidth();
		int rightTextWidth = line.getRight().isEmpty() ? 0 : fm.stringWidth(line.getRight());
		rightX = width - rightTextWidth - (icon != null && rightTextWidth > 0 ? icon.getWidth() + ICON_GAP : 0);
		rightIconX = rightIcon == null ? 0 : rightX - ICON_GAP - rightIcon.getWidth();
		rightEdge = rightPart == 0 ? 0 : width;

		if (!line.getLabel().isEmpty())
		{
			// Labels share one column so values line up across lines.
			valueX = labelColumn(fm);
		}
		else
		{
			valueX = line.isIndented() ? INDENT : 0;
		}
		int available = Math.max(width - valueX - (rightPart == 0 ? 0 : rightPart + RIGHT_GAP), 0);
		drawn.clear();
		if (line.hasPartIcons())
		{
			// Drop the words of the last parts first, so the first (usually most important) keeps its name.
			for (int keep = line.getParts().size(); keep >= 0; keep--)
			{
				if (layoutParts(fm, available, keep))
				{
					return;
				}
			}
		}
		// No part icons, or even icons alone do not fit: one plain text, shortened.
		drawn.clear();
		fittedText = ellipsize(line.getText(), available, fm);
		cachedTextWidth = fm.stringWidth(fittedText);
		drawn.add(new Drawn(null, fittedText, 0, 0));
	}

	/**
	 * Lays the parts out in one row, each icon in front of its text. Parts from index {@code keep} on that have an
	 * icon are drawn as the icon alone (the icons still tell the styles apart). False when the row does not fit.
	 */
	private boolean layoutParts(FontMetrics fm, int available, int keep)
	{
		drawn.clear();
		List<String> texts = new ArrayList<>();
		int x = 0;
		for (int i = 0; i < line.getParts().size(); i++)
		{
			OverlayLine.Part part = line.getParts().get(i);
			if (x > 0)
			{
				x += PART_GAP;
			}
			BufferedImage image = image(part.getIcon());
			String text = i >= keep && image != null ? "" : part.getText();
			int start = x;
			if (image != null)
			{
				x += image.getWidth() + (text.isEmpty() ? 0 : ICON_GAP);
			}
			int textX = x;
			x += fm.stringWidth(text);
			drawn.add(new Drawn(image, text, start, textX));
			if (!text.isEmpty())
			{
				texts.add(text);
			}
		}
		if (x > available)
		{
			return false;
		}
		fittedText = String.join(OverlayLine.LIST_SEP, texts);
		cachedTextWidth = x;
		return true;
	}

	static int labelColumn(FontMetrics fm)
	{
		int widest = 0;
		for (String label : new String[]{OverlayModel.LABEL_ATTACKS, OverlayModel.LABEL_WEAK, OverlayModel.LABEL_USE})
		{
			widest = Math.max(widest, fm.stringWidth(label));
		}
		return widest + LABEL_GAP;
	}

	static String ellipsize(String text, int width, FontMetrics fm)
	{
		if (fm.stringWidth(text) <= width)
		{
			return text;
		}
		int room = width - fm.stringWidth(ELLIPSIS);
		int end = text.length();
		while (end > 0 && fm.stringWidth(text.substring(0, end)) > room)
		{
			end--;
		}
		// Do not leave a dangling separator or space before the dots.
		String head = text.substring(0, end).replaceAll("[\\s·,:(]+$", "");
		return head.isEmpty() ? "" : head + ELLIPSIS;
	}

	private static void drawIcon(Graphics2D graphics, BufferedImage image, int x, int y)
	{
		// Sit the icon on the baseline (one pixel below, like the glyphs' shadow) so it stays within its line.
		graphics.drawImage(image, x, y + 1 - image.getHeight(), null);
	}

	private void draw(Graphics2D graphics, String text, Color color, int x, int y)
	{
		textComponent.setText(text);
		textComponent.setColor(color);
		textComponent.setPosition(x, y);
		textComponent.render(graphics);
	}

	static Color color(OverlayLine.Tone tone)
	{
		switch (tone)
		{
			case DIM:
				return DIM;
			case ACCENT:
				return ACCENT;
			case WARNING:
				return WARNING;
			default:
				return PRIMARY;
		}
	}
}
