package com.slayercompanion.ui.panel;

import java.awt.Dimension;
import java.util.Objects;
import java.util.Optional;
import javax.swing.JPanel;
import net.runelite.client.ui.DynamicGridLayout;

/**
 * One part of the panel, built from one part of the state. Rebuilds only when its part changes, so frequent
 * updates (a kill lowering the count) touch the header and nothing else.
 */
abstract class Section<T> extends JPanel
{
	private boolean initialised;
	private Optional<T> shown = Optional.empty();

	Section()
	{
		setLayout(new DynamicGridLayout(0, 1, 0, PanelUi.ROW_GAP));
		setOpaque(false);
		setBorder(PanelUi.sectionBorder());
		setVisible(false);
	}

	/**
	 * EDT only. Hides the section when the part is empty.
	 *
	 * @return whether anything changed
	 */
	final boolean show(Optional<T> part)
	{
		PanelUi.assertEdt();
		if (initialised && Objects.equals(part, shown))
		{
			return false;
		}
		initialised = true;
		shown = part;
		removeAll();
		if (part.isPresent())
		{
			build(part.get());
		}
		setVisible(part.isPresent());
		return true;
	}

	@Override
	public Dimension getPreferredSize()
	{
		// The panel's grid layout does not skip hidden children; a hidden section takes no room.
		return isVisible() ? super.getPreferredSize() : new Dimension(0, 0);
	}

	/** Adds this section's components for the part; the section is empty when called. */
	protected abstract void build(T part);
}
