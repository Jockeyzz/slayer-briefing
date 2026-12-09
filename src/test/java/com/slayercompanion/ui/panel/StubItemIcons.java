package com.slayercompanion.ui.panel;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import net.runelite.client.ui.FontManager;

/**
 * Item pictures without a client: a tinted tile with the item's initials. Item sprites live in the game cache and
 * are drawn by the client, so they cannot be rendered off-screen.
 */
public class StubItemIcons implements ItemIcons
{
	private final Map<Integer, ImageIcon> cache = new HashMap<>();
	private int applied;

	@Override
	public void apply(JLabel label, int itemId, String name)
	{
		PanelUi.assertEdt();
		applied++;
		label.setIcon(cache.computeIfAbsent(itemId, id -> new ImageIcon(draw(id, name))));
	}

	/** How many icons were requested; the update test uses it to see that unchanged sections are not rebuilt. */
	public int getApplied()
	{
		return applied;
	}

	private static BufferedImage draw(int id, String name)
	{
		BufferedImage img = new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		float hue = (id * 0.6180339f) % 1f;
		g.setColor(Color.getHSBColor(hue, 0.35f, 0.55f));
		g.fillRoundRect(3, 2, 30, 28, 8, 8);
		g.setColor(Color.getHSBColor(hue, 0.35f, 0.3f));
		g.drawRoundRect(3, 2, 29, 27, 8, 8);
		String initials = initials(name);
		g.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics fm = g.getFontMetrics();
		int x = (36 - fm.stringWidth(initials)) / 2;
		g.setColor(Color.BLACK);
		g.drawString(initials, x + 1, 21);
		g.setColor(Color.WHITE);
		g.drawString(initials, x, 20);
		g.dispose();
		return img;
	}

	private static String initials(String name)
	{
		StringBuilder out = new StringBuilder();
		for (String word : name.split("[\\s(]+"))
		{
			if (!word.isEmpty() && Character.isLetterOrDigit(word.charAt(0)) && out.length() < 2)
			{
				out.append(word.charAt(0));
			}
		}
		return out.toString().toUpperCase(Locale.ROOT);
	}
}
