package com.slayercompanion.ui.panel;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/** Shared look of the panel: colours, fonts and the few building blocks every section uses. */
final class PanelUi
{
	/** Usable width inside the panel's border. */
	static final int WIDTH = PluginPanel.PANEL_WIDTH - 2 * PluginPanel.BORDER_OFFSET;

	static final Color HEADING = Color.WHITE;
	static final Color TEXT = ColorScheme.TEXT_COLOR;
	static final Color DIM = ColorScheme.LIGHT_GRAY_COLOR;
	static final Color ACCENT = ColorScheme.BRAND_ORANGE;
	static final Color WARNING = ColorScheme.PROGRESS_ERROR_COLOR;
	static final Color GOOD = ColorScheme.PROGRESS_COMPLETE_COLOR;
	static final Color SLOT = ColorScheme.DARKER_GRAY_COLOR;
	static final Color BAR = ColorScheme.MEDIUM_GRAY_COLOR;

	static final int SECTION_GAP = 10;
	static final int ROW_GAP = 2;

	private PanelUi()
	{
	}

	static Font small()
	{
		return FontManager.getRunescapeSmallFont();
	}

	static Font regular()
	{
		return FontManager.getRunescapeFont();
	}

	static Font bold()
	{
		return FontManager.getRunescapeBoldFont();
	}

	/** Swing components must only be touched on the EDT; checked when assertions are on (tests, dev client). */
	static void assertEdt()
	{
		assert SwingUtilities.isEventDispatchThread() : "panel touched off the EDT: " + Thread.currentThread().getName();
	}

	static JLabel label(String text, Font font, Color color)
	{
		JLabel l = new JLabel(text);
		l.setFont(font);
		l.setForeground(color);
		return l;
	}

	static JLabel title(String text)
	{
		return label(text, bold(), HEADING);
	}

	/** A transparent single-column container whose rows take the full width. */
	static JPanel column(int gap)
	{
		JPanel p = new JPanel(new DynamicGridLayout(0, 1, 0, gap));
		p.setOpaque(false);
		return p;
	}

	/** Left and right parts on one line, the right one right-aligned. */
	static JPanel row(JComponent left, JComponent right)
	{
		JPanel p = new JPanel(new BorderLayout(6, 0));
		p.setOpaque(false);
		p.add(left, BorderLayout.CENTER);
		if (right != null)
		{
			p.add(right, BorderLayout.EAST);
		}
		return p;
	}

	/** "Label  value" with a fixed-width dim label column, so rows of facts line up. */
	static JPanel fact(String label, JComponent value, int labelWidth)
	{
		JPanel p = new JPanel(new BorderLayout(4, 0));
		p.setOpaque(false);
		JLabel l = label(label, small(), DIM);
		l.setPreferredSize(new Dimension(labelWidth, l.getPreferredSize().height));
		l.setVerticalAlignment(JLabel.TOP);
		p.add(l, BorderLayout.WEST);
		p.add(value, BorderLayout.CENTER);
		return p;
	}

	/** Text wrapped at word boundaries to the given width, one label per line. */
	static JComponent wrapped(String text, Font font, Color color, int width)
	{
		JPanel p = column(0);
		JLabel probe = new JLabel();
		for (String line : wrap(text, probe.getFontMetrics(font), width))
		{
			p.add(label(line, font, color));
		}
		return p;
	}

	/** Greedy word wrap; a word wider than the line is broken between characters. */
	static List<String> wrap(String text, FontMetrics fm, int width)
	{
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.trim().split("\\s+"))
		{
			String candidate = line.length() == 0 ? word : line + " " + word;
			if (fm.stringWidth(candidate) <= width)
			{
				line.setLength(0);
				line.append(candidate);
				continue;
			}
			if (line.length() > 0)
			{
				lines.add(line.toString());
				line.setLength(0);
			}
			String rest = word;
			while (fm.stringWidth(rest) > width && rest.length() > 1)
			{
				int cut = rest.length() - 1;
				while (cut > 1 && fm.stringWidth(rest.substring(0, cut)) > width)
				{
					cut--;
				}
				lines.add(rest.substring(0, cut));
				rest = rest.substring(cut);
			}
			line.append(rest);
		}
		if (line.length() > 0)
		{
			lines.add(line.toString());
		}
		return lines;
	}

	static EmptyBorder sectionBorder()
	{
		return new EmptyBorder(SECTION_GAP, 0, 0, 0);
	}
}
