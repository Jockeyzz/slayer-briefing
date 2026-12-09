package com.slayercompanion.ui.overlay;

import com.slayercompanion.ui.snapshot.SnapshotKit;
import com.slayercompanion.ui.snapshot.SnapshotKit.Background;
import com.slayercompanion.ui.snapshot.SnapshotKit.Cell;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.runelite.client.game.SkillIconManager;

/**
 * {@code ./gradlew snapshots}: renders every overlay state over each background at 1x and 2x into
 * {@code build/snapshots/overlay/}, plus {@code overlay-contact-sheet.png} with all states on one page.
 */
public final class OverlaySnapshots
{
	private OverlaySnapshots()
	{
	}

	public static void main(String[] args)
	{
		File dir = new File(args.length > 0 ? args[0] : "build/snapshots");
		List<List<Cell>> rows = new ArrayList<>();
		TaskOverlay overlay = new TaskOverlay(new SkillIconManager());
		stubElementIcons(overlay);
		for (OverlayStates.State state : OverlayStates.all())
		{
			overlay.setAdvice(state.getAdvice());
			List<Cell> row = new ArrayList<>();
			for (Background bg : Background.values())
			{
				BufferedImage image = SnapshotKit.render(overlay, bg);
				String base = "overlay/" + state.getName() + "-" + bg.name().toLowerCase(Locale.ROOT);
				SnapshotKit.write(image, new File(dir, base + "@1x.png"));
				SnapshotKit.write(SnapshotKit.scale(image, 2), new File(dir, base + "@2x.png"));
				row.add(new Cell(bg == Background.GRASS ? state.getCaption() : "", image));
			}
			if (state.getName().equals("normal"))
			{
				row.add(new Cell("2x (stretched)", SnapshotKit.scale(SnapshotKit.render(overlay, Background.CAVE), 2)));
			}
			rows.add(row);
		}
		overlay.setAdvice(null);
		if (SnapshotKit.render(overlay, Background.GRASS) != null)
		{
			throw new IllegalStateException("overlay rendered without advice");
		}
		File sheet = new File(dir, "overlay-contact-sheet.png");
		SnapshotKit.write(SnapshotKit.contactSheet("Slayer Briefing overlay: all states (no task: hidden)", rows),
			sheet);
		System.out.println("wrote " + sheet.getAbsolutePath());
	}

	/**
	 * Rune pictures come from the game cache, which snapshots do not have: plain dots in the rune's colour stand
	 * in for them, so the layout with an element icon is still checked.
	 */
	static void stubElementIcons(TaskOverlay overlay)
	{
		overlay.setIcon(OverlayLine.Icon.FIRE, dot(new Color(230, 80, 30)));
		overlay.setIcon(OverlayLine.Icon.WATER, dot(new Color(40, 110, 230)));
		overlay.setIcon(OverlayLine.Icon.EARTH, dot(new Color(140, 95, 50)));
		overlay.setIcon(OverlayLine.Icon.AIR, dot(new Color(225, 225, 225)));
	}

	private static BufferedImage dot(Color color)
	{
		int size = TaskOverlay.ICON_HEIGHT;
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(color);
		g.fillOval(1, 1, size - 2, size - 2);
		g.dispose();
		return image;
	}
}
