package com.slayercompanion.ui.panel;

import com.google.inject.ImplementedBy;
import javax.swing.JLabel;

/**
 * Puts an item's picture on a label. The runtime version uses {@code ItemManager}, which needs a running client;
 * tests and snapshots use drawn placeholders.
 */
@ImplementedBy(ItemManagerIcons.class)
public interface ItemIcons
{
	/**
	 * EDT only. The icon may arrive later; implementations make sure the label repaints when it does.
	 *
	 * @param name the item's name, for implementations that cannot look it up
	 */
	void apply(JLabel label, int itemId, String name);
}
