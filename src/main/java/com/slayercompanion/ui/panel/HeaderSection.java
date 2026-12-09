package com.slayercompanion.ui.panel;

import com.slayercompanion.advice.TaskHeader;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/** Task name and remaining count, who assigned it, and the monster's levels. */
class HeaderSection extends Section<TaskHeader>
{
	HeaderSection()
	{
		setBorder(new EmptyBorder(6, 0, 0, 0));
	}

	@Override
	protected void build(TaskHeader h)
	{
		JLabel count = PanelUi.label(h.getRemaining() + " left", PanelUi.regular(), PanelUi.HEADING);
		int nameWidth = PanelUi.WIDTH - count.getPreferredSize().width - 6;
		JComponent name = PanelUi.wrapped(h.getTaskName(), PanelUi.bold(), PanelUi.HEADING, nameWidth);
		JPanel top = PanelUi.row(name, count);
		count.setVerticalAlignment(JLabel.TOP);
		add(top);

		List<String> who = new ArrayList<>();
		h.getMasterName().ifPresent(who::add);
		h.getKonarArea().ifPresent(a -> who.add("in " + a));
		if (!who.isEmpty())
		{
			add(PanelUi.wrapped(String.join(" ", who), PanelUi.small(), PanelUi.DIM, PanelUi.WIDTH));
		}

		List<String> facts = new ArrayList<>();
		h.getMonsterCombatLevel().ifPresent(l -> facts.add("Combat " + l));
		h.getSlayerLevel().ifPresent(l -> facts.add("Slayer req. " + l));
		h.getInitialAmount().ifPresent(n -> facts.add("Assigned " + n));
		if (h.isBoss())
		{
			facts.add("Boss task");
		}
		if (!facts.isEmpty())
		{
			// Wraps: a boss with a four-digit assignment and "Slayer req. 93" no longer fits one line.
			add(PanelUi.wrapped(String.join(" · ", facts), PanelUi.small(), PanelUi.TEXT, PanelUi.WIDTH));
		}
	}
}
