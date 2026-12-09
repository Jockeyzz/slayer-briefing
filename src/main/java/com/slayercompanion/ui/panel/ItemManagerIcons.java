package com.slayercompanion.ui.panel;

import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.JLabel;
import net.runelite.client.game.ItemManager;

/** Item pictures from the client's sprite cache. */
@Singleton
public class ItemManagerIcons implements ItemIcons
{
	private final ItemManager itemManager;

	@Inject
	ItemManagerIcons(ItemManager itemManager)
	{
		this.itemManager = itemManager;
	}

	@Override
	public void apply(JLabel label, int itemId, String name)
	{
		// The image starts blank and is filled on the client thread; addTo repaints the label when it is.
		itemManager.getImage(itemId).addTo(label);
	}
}
