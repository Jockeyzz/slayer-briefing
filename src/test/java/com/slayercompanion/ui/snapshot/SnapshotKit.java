package com.slayercompanion.ui.snapshot;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import lombok.Value;
import net.runelite.client.ui.overlay.Overlay;

/**
 * Off-screen rendering for visual review (docs/TESTING.md layer 6): draws an overlay over a game-like background,
 * scales it like the client's stretched mode, and lays many renders out on one contact sheet. The output is for
 * eyes, not pixel diffs.
 */
public final class SnapshotKit
{
	/** Procedural stand-ins for the game view, from bright daylight to a dark cave (no game art is bundled). */
	public enum Background
	{
		GRASS(new Color(92, 118, 58), new Color(120, 104, 70), 26),
		SNOW(new Color(214, 220, 226), new Color(170, 180, 190), 14),
		CAVE(new Color(38, 33, 30), new Color(62, 52, 44), 12);

		private final Color base;
		private final Color patch;
		private final int noise;

		Background(Color base, Color patch, int noise)
		{
			this.base = base;
			this.patch = patch;
			this.noise = noise;
		}

		public BufferedImage paint(int width, int height)
		{
			BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
			// Fixed seed: the same background every run, so successive snapshots compare by eye.
			Random random = new Random(ordinal() * 7919L + 17);
			int tile = 6;
			for (int ty = 0; ty < height; ty += tile)
			{
				for (int tx = 0; tx < width; tx += tile)
				{
					// Low-frequency patches (paths, rocks) plus per-tile noise, like the game's flat-shaded ground.
					double p = 0.5 + 0.25 * Math.sin(tx / 37.0) * Math.cos(ty / 23.0) + 0.25 * Math.sin((tx + ty) / 51.0);
					Color c = mix(base, patch, Math.max(0, Math.min(1, p * p)));
					int n = random.nextInt(noise * 2 + 1) - noise;
					int rgb = new Color(clamp(c.getRed() + n), clamp(c.getGreen() + n), clamp(c.getBlue() + n)).getRGB();
					for (int y = ty; y < Math.min(height, ty + tile); y++)
					{
						for (int x = tx; x < Math.min(width, tx + tile); x++)
						{
							img.setRGB(x, y, rgb);
						}
					}
				}
			}
			return img;
		}
	}

	@Value
	public static class Cell
	{
		String caption;
		BufferedImage image;
	}

	private static final int PAD = 10;

	private SnapshotKit()
	{
	}

	/**
	 * Renders the overlay over the background. Returns null when the overlay renders nothing. Renders twice first:
	 * PanelComponent sizes its background from the previous frame.
	 */
	public static BufferedImage render(Overlay overlay, Background background)
	{
		BufferedImage scratch = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB);
		Dimension size = null;
		for (int pass = 0; pass < 2; pass++)
		{
			Graphics2D g = scratch.createGraphics();
			size = overlay.render(g);
			g.dispose();
			if (size == null)
			{
				return null;
			}
		}
		BufferedImage img = background.paint(size.width + 2 * PAD, size.height + 2 * PAD);
		Graphics2D g = img.createGraphics();
		g.translate(PAD, PAD);
		overlay.render(g);
		g.dispose();
		return img;
	}

	/**
	 * Paints a Swing component off-screen at the given size, after laying out its whole tree (twice: wrapped rows
	 * learn their width on the first pass). EDT only.
	 */
	public static BufferedImage paint(JComponent component, int width, int height)
	{
		component.setSize(width, height);
		layoutTree(component);
		layoutTree(component);
		BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		component.printAll(g);
		g.dispose();
		return img;
	}

	private static void layoutTree(Component c)
	{
		if (c instanceof Container)
		{
			Container container = (Container) c;
			container.doLayout();
			for (Component child : container.getComponents())
			{
				layoutTree(child);
			}
		}
	}

	/** Nearest-neighbour upscale, like the client's integer stretched mode. */
	public static BufferedImage scale(BufferedImage src, int factor)
	{
		BufferedImage out = new BufferedImage(src.getWidth() * factor, src.getHeight() * factor, src.getType());
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.drawImage(src, 0, 0, out.getWidth(), out.getHeight(), null);
		g.dispose();
		return out;
	}

	/** Rows of captioned cells on a neutral sheet; each row is one list. */
	public static BufferedImage contactSheet(String title, List<List<Cell>> rows)
	{
		int gap = 14;
		int captionHeight = 16;
		int width = 0;
		int height = 34;
		for (List<Cell> row : rows)
		{
			int w = gap;
			int h = 0;
			for (Cell c : row)
			{
				w += c.getImage().getWidth() + gap;
				h = Math.max(h, c.getImage().getHeight());
			}
			width = Math.max(width, w);
			height += captionHeight + h + gap;
		}
		BufferedImage sheet = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = sheet.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(new Color(236, 236, 232));
		g.fillRect(0, 0, width, height);
		g.setColor(new Color(40, 40, 40));
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
		g.drawString(title, gap, 22);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
		int y = 34;
		for (List<Cell> row : rows)
		{
			int x = gap;
			int h = 0;
			for (Cell c : row)
			{
				g.setColor(new Color(60, 60, 60));
				g.drawString(c.getCaption(), x, y + 12);
				g.drawImage(c.getImage(), x, y + captionHeight, null);
				x += c.getImage().getWidth() + gap;
				h = Math.max(h, c.getImage().getHeight());
			}
			y += captionHeight + h + gap;
		}
		g.dispose();
		return sheet;
	}

	public static void write(BufferedImage image, File file)
	{
		try
		{
			file.getParentFile().mkdirs();
			ImageIO.write(image, "png", file);
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	private static Color mix(Color a, Color b, double t)
	{
		return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
			(int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
			(int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
	}

	private static int clamp(int v)
	{
		return Math.max(0, Math.min(255, v));
	}
}
