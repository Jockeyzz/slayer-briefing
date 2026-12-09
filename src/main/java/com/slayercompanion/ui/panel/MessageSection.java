package com.slayercompanion.ui.panel;

import javax.swing.border.EmptyBorder;

/** "No slayer task", "Not logged in", "Working out your task...". */
class MessageSection extends Section<PanelModel.Message>
{
	MessageSection()
	{
		setBorder(new EmptyBorder(4, 0, 0, 0));
	}

	@Override
	protected void build(PanelModel.Message message)
	{
		add(PanelUi.title(message.getTitle()));
		add(PanelUi.wrapped(message.getText(), PanelUi.small(), PanelUi.DIM, PanelUi.WIDTH));
	}
}
