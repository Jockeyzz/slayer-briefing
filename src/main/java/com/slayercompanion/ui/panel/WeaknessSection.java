package com.slayercompanion.ui.panel;

import com.slayercompanion.advice.DefenceType;
import com.slayercompanion.advice.WeaknessSummary;
import com.slayercompanion.ui.overlay.OverlayModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** The monster's defence bonuses as bars (shorter = weaker), the weakest picked out, and any elemental weakness. */
class WeaknessSection extends Section<WeaknessSummary>
{
	private static final int NAME_WIDTH = 92;
	private static final int VALUE_WIDTH = 28;
	private static final int BAR_HEIGHT = 6;

	@Override
	protected void build(WeaknessSummary w)
	{
		add(PanelUi.title("Weakness"));
		String weakest = w.isMeaningful() ? String.join(", ", w.weakestNames()) : "no clear weak spot";
		add(PanelUi.fact("Weakest", PanelUi.wrapped(weakest, PanelUi.small(), w.isMeaningful() ? PanelUi.HEADING
			: PanelUi.DIM, PanelUi.WIDTH - ThreatSection.LABEL_WIDTH - 4), ThreatSection.LABEL_WIDTH));
		w.getElemental().ifPresent(e -> add(PanelUi.fact("Element",
			PanelUi.label(OverlayModel.elemental(e), PanelUi.small(), PanelUi.HEADING), ThreatSection.LABEL_WIDTH)));

		int min = 0;
		int max = 0;
		for (int v : w.getBonuses().values())
		{
			min = Math.min(min, v);
			max = Math.max(max, v);
		}
		for (Map.Entry<DefenceType, Integer> e : w.getBonuses().entrySet())
		{
			boolean weak = w.isMeaningful() && w.getWeakest().contains(e.getKey());
			add(barRow(e.getKey().getDisplayName(), e.getValue(), min, max, weak));
		}
	}

	private static JPanel barRow(String name, int value, int min, int max, boolean weak)
	{
		Color text = weak ? PanelUi.HEADING : PanelUi.DIM;
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		JLabel n = PanelUi.label(name, PanelUi.small(), text);
		n.setPreferredSize(new Dimension(NAME_WIDTH, n.getPreferredSize().height));
		JLabel v = PanelUi.label(Integer.toString(value), PanelUi.small(), text);
		v.setHorizontalAlignment(JLabel.RIGHT);
		v.setPreferredSize(new Dimension(VALUE_WIDTH, v.getPreferredSize().height));
		row.add(n, BorderLayout.WEST);
		row.add(new Bar(value, min, max, weak ? PanelUi.HEADING : PanelUi.BAR), BorderLayout.CENTER);
		row.add(v, BorderLayout.EAST);
		return row;
	}

	/** A horizontal bar from the zero line; negative bonuses grow left of it. */
	private static final class Bar extends JComponent
	{
		private final int value;
		private final int min;
		private final int max;
		private final Color colour;

		Bar(int value, int min, int max, Color colour)
		{
			this.value = value;
			this.min = min;
			this.max = max;
			this.colour = colour;
			setPreferredSize(new Dimension(10, BAR_HEIGHT));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			int range = Math.max(1, max - min);
			int w = getWidth();
			int zero = (int) Math.round((double) -min / range * w);
			int end = (int) Math.round((double) (value - min) / range * w);
			int y = (getHeight() - BAR_HEIGHT) / 2;
			g.setColor(PanelUi.SLOT);
			g.fillRect(0, y, w, BAR_HEIGHT);
			g.setColor(colour);
			int from = Math.min(zero, end);
			// Always a sliver, so a zero bonus still reads as a (tiny) bar rather than a gap.
			g.fillRect(from, y, Math.max(1, Math.abs(end - zero)), BAR_HEIGHT);
		}
	}
}
