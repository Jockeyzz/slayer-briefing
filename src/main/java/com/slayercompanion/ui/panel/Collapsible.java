package com.slayercompanion.ui.panel;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/** A heading that shows or hides what is under it; starts collapsed. */
class Collapsible extends JPanel
{
	private final JComponent body;
	private final JLabel toggle = PanelUi.label("show", PanelUi.small(), PanelUi.DIM);

	Collapsible(String heading, JComponent body)
	{
		super(new BorderLayout());
		this.body = body;
		setOpaque(false);
		JPanel header = PanelUi.row(PanelUi.label(heading, PanelUi.small(), PanelUi.TEXT), toggle);
		header.setBorder(new EmptyBorder(2, 0, 2, 0));
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		header.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				setExpanded(!isExpanded());
			}
		});
		add(header, BorderLayout.NORTH);
		add(body, BorderLayout.CENTER);
		body.setVisible(false);
	}

	boolean isExpanded()
	{
		return body.isVisible();
	}

	/** EDT only. */
	void setExpanded(boolean expanded)
	{
		PanelUi.assertEdt();
		body.setVisible(expanded);
		toggle.setText(expanded ? "hide" : "show");
		revalidate();
		repaint();
	}
}
