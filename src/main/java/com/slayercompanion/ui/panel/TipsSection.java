package com.slayercompanion.ui.panel;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.data.TaskInfo;
import javax.swing.JComponent;

/** Task tips from the wiki; each one's source page is its tooltip. */
class TipsSection extends Section<ImmutableList<TaskInfo.Note>>
{
	@Override
	protected void build(ImmutableList<TaskInfo.Note> tips)
	{
		add(PanelUi.title("Tips"));
		for (TaskInfo.Note tip : tips)
		{
			JComponent text = PanelUi.wrapped(tip.getText(), PanelUi.small(), PanelUi.TEXT, PanelUi.WIDTH);
			text.setToolTipText(tip.getSource());
			add(text);
		}
	}
}
