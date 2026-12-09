package com.slayercompanion.ui.panel;

import java.awt.BorderLayout;
import java.util.function.Consumer;
import javax.swing.JCheckBox;
import javax.swing.JPanel;

/**
 * Top row of the panel: shows or hides the in-game overlay without opening the config. It only reports clicks;
 * the shown state follows the {@code showOverlay} config item, so this box and the config stay in step.
 */
class OverlayToggle extends JPanel
{
	static final String TEXT = "Show overlay";

	private final JCheckBox box = new JCheckBox(TEXT);
	private Consumer<Boolean> listener = v ->
	{
	};

	OverlayToggle()
	{
		setLayout(new BorderLayout());
		setOpaque(false);
		box.setFont(PanelUi.small());
		box.setForeground(PanelUi.TEXT);
		box.setOpaque(false);
		box.setFocusPainted(false);
		box.setToolTipText("Shows or hides the in-game overlay (same as the plugin's Show overlay option)");
		box.setSelected(true);
		box.addActionListener(e -> listener.accept(box.isSelected()));
		add(box, BorderLayout.WEST);
	}

	/** EDT. */
	void setShown(boolean shown)
	{
		PanelUi.assertEdt();
		box.setSelected(shown);
	}

	/** EDT. */
	void setListener(Consumer<Boolean> listener)
	{
		PanelUi.assertEdt();
		this.listener = listener;
	}

	JCheckBox box()
	{
		return box;
	}
}
