package com.slayercompanion.ui.panel;

import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.ui.snapshot.SnapshotKit;
import com.slayercompanion.ui.snapshot.SnapshotKit.Cell;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;

/**
 * Renders every panel state to {@code <dir>/panel/<state>.png} at the sidebar's width and full scroll height, a few
 * interaction variants, an above-the-fold view inside the scroll pane, and {@code panel-contact-sheet.png}.
 */
public final class PanelSnapshots
{
	/** Roughly the sidebar's visible height in a default-size client. */
	private static final int FOLD_HEIGHT = 560;
	private static final int PER_ROW = 6;

	private PanelSnapshots()
	{
	}

	public static void main(String[] args) throws InterruptedException, InvocationTargetException
	{
		File dir = new File(args.length > 0 ? args[0] : "build/snapshots");
		SwingUtilities.invokeAndWait(() -> run(dir));
	}

	private static void run(File dir)
	{
		RuneLiteLAF.setup();
		List<List<Cell>> rows = new ArrayList<>();
		List<Cell> row = new ArrayList<>();
		boolean otherPlacesShown = false;
		for (PanelStates.Named named : PanelStates.all())
		{
			SlayerCompanionPanel panel = new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE);
			panel.update(named.getState());
			BufferedImage full = full(panel);
			SnapshotKit.write(full, new File(dir, "panel/" + named.getName() + ".png"));
			row = add(rows, row, new Cell(named.getCaption(), full));

			if (named.getName().equals("normal"))
			{
				for (CombatStyle style : new CombatStyle[]{CombatStyle.RANGED, CombatStyle.MAGIC})
				{
					panel.gearSection().select(style);
					BufferedImage tab = full(panel);
					String name = "normal-tab-" + style.name().toLowerCase(Locale.ROOT);
					SnapshotKit.write(tab, new File(dir, "panel/" + name + ".png"));
					row = add(rows, row, new Cell("tab " + style.name().toLowerCase(Locale.ROOT), tab));
				}
				panel.gearSection().select(CombatStyle.MELEE);
				expandAll(panel);
				BufferedImage expanded = full(panel);
				SnapshotKit.write(expanded, new File(dir, "panel/normal-expanded.png"));
				row = add(rows, row, new Cell("other places expanded", expanded));

				SlayerCompanionPanel fresh = new SlayerCompanionPanel(new StubItemIcons(), PanelStates.ZONE);
				fresh.update(named.getState());
				JPanel wrapped = fresh.getWrappedPanel();
				BufferedImage fold = SnapshotKit.paint(wrapped, PluginPanel.PANEL_WIDTH + PluginPanel.SCROLLBAR_WIDTH,
					FOLD_HEIGHT);
				SnapshotKit.write(fold, new File(dir, "panel/normal-fold.png"));
				row = add(rows, row, new Cell("in the sidebar (first screen)", fold));
			}
			else if (!otherPlacesShown && !panel.locationSection().otherPathButtons().isEmpty())
			{
				// The first state with other reachable places: their "Path here" buttons.
				otherPlacesShown = true;
				expandAll(panel);
				BufferedImage others = full(panel);
				SnapshotKit.write(others, new File(dir, "panel/" + named.getName() + "-other-places.png"));
				row = add(rows, row, new Cell(named.getCaption() + ", other places expanded", others));
			}
		}
		if (!row.isEmpty())
		{
			rows.add(row);
		}
		File sheet = new File(dir, "panel-contact-sheet.png");
		SnapshotKit.write(SnapshotKit.contactSheet("Slayer Briefing side panel: all states", rows), sheet);
		System.out.println("wrote " + sheet.getAbsolutePath());
	}

	private static BufferedImage full(SlayerCompanionPanel panel)
	{
		// Lay out once at the panel width so wrapped rows know their size, then paint at the full height.
		SnapshotKit.paint(panel, PluginPanel.PANEL_WIDTH, 10);
		int height = panel.getPreferredSize().height;
		return SnapshotKit.paint(panel, PluginPanel.PANEL_WIDTH, height);
	}

	private static List<Cell> add(List<List<Cell>> rows, List<Cell> row, Cell cell)
	{
		row.add(cell);
		if (row.size() < PER_ROW)
		{
			return row;
		}
		rows.add(row);
		return new ArrayList<>();
	}

	static void expandAll(Component c)
	{
		if (c instanceof Collapsible)
		{
			((Collapsible) c).setExpanded(true);
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				expandAll(child);
			}
		}
	}
}
