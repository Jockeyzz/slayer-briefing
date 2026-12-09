package com.slayercompanion.ui.panel;

import com.google.common.collect.ImmutableList;
import java.awt.Color;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;

/** Prompts and warnings at the top, each on a darker card with a coloured edge so it is seen first. */
class NoticeSection extends Section<ImmutableList<PanelModel.Notice>>
{
	private static final int EDGE = 3;
	private static final int PAD = 6;

	NoticeSection()
	{
		setBorder(new EmptyBorder(4, 0, 0, 0));
	}

	@Override
	protected void build(ImmutableList<PanelModel.Notice> notices)
	{
		for (PanelModel.Notice n : notices)
		{
			add(card(n));
		}
	}

	private static JPanel card(PanelModel.Notice n)
	{
		Color edge = colour(n.getTone());
		JPanel card = PanelUi.column(1);
		card.setOpaque(true);
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, EDGE, 0, 0, edge),
			new EmptyBorder(PAD - 1, PAD, PAD, PAD)));
		int width = PanelUi.WIDTH - EDGE - 2 * PAD;
		card.add(PanelUi.wrapped(n.getTitle(), PanelUi.bold(), n.getTone() == PanelModel.Notice.Tone.WARNING
			? PanelUi.WARNING : PanelUi.HEADING, width));
		if (!n.getText().isEmpty())
		{
			card.add(PanelUi.wrapped(n.getText(), PanelUi.small(), PanelUi.TEXT, width));
		}
		return card;
	}

	static Color colour(PanelModel.Notice.Tone tone)
	{
		switch (tone)
		{
			case PROMPT:
				return PanelUi.ACCENT;
			case WARNING:
				return PanelUi.WARNING;
			default:
				return PanelUi.BAR;
		}
	}
}
