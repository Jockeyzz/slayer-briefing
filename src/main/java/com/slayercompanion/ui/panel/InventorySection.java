package com.slayercompanion.ui.panel;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.InventoryItem;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.util.Optional;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** What to bring, in the advice's order: mandatory items first, then travel, cures, ammo, runes and extras. */
class InventorySection extends Section<ImmutableList<InventoryItem>>
{
	private static final int TEXT_WIDTH = PanelUi.WIDTH - GearSection.SLOT_WIDTH - 6;

	private final ItemIcons icons;

	InventorySection(ItemIcons icons)
	{
		this.icons = icons;
	}

	@Override
	protected void build(ImmutableList<InventoryItem> items)
	{
		add(PanelUi.title("Bring"));
		for (InventoryItem item : items)
		{
			add(row(item));
		}
	}

	private JPanel row(InventoryItem item)
	{
		JLabel icon = new JLabel();
		icon.setOpaque(true);
		icon.setBackground(PanelUi.SLOT);
		icon.setHorizontalAlignment(JLabel.CENTER);
		icon.setVerticalAlignment(JLabel.CENTER);
		icon.setPreferredSize(new Dimension(GearSection.SLOT_WIDTH, GearSection.SLOT_HEIGHT));
		Optional<Integer> shown = item.getOwnedItemId();
		if (!shown.isPresent() && !item.getItemIds().isEmpty())
		{
			shown = Optional.of(item.getItemIds().get(0));
		}
		shown.ifPresent(id -> icons.apply(icon, id, item.getLabel()));
		icon.setToolTipText(GearSection.escape(item.getLabel()));

		boolean missing = item.getOwnership() == InventoryItem.Ownership.MISSING;
		Color colour = missing && item.isMandatory() ? PanelUi.WARNING : PanelUi.HEADING;
		JPanel text = PanelUi.column(0);
		JLabel quantity = PanelUi.label(item.getQuantity().orElse(""), PanelUi.small(), PanelUi.DIM);
		// A short amount ("x 2") sits right of the name; a long one ("5 Fire rune, 1 Death rune per cast") below it.
		boolean beside = item.getQuantity().isPresent() && quantity.getPreferredSize().width <= TEXT_WIDTH / 3;
		int labelWidth = TEXT_WIDTH - (beside ? quantity.getPreferredSize().width + 6 : 0);
		text.add(PanelUi.row(PanelUi.wrapped(item.getLabel(), PanelUi.small(), colour, labelWidth),
			beside ? quantity : null));
		if (item.getQuantity().isPresent() && !beside)
		{
			text.add(PanelUi.wrapped(item.getQuantity().get(), PanelUi.small(), PanelUi.TEXT, TEXT_WIDTH));
		}
		String note = missing ? (item.isMandatory() ? "Required, not owned. " : "Not owned. ") + item.getReason()
			: item.getReason();
		if (!note.isEmpty())
		{
			text.add(PanelUi.wrapped(note, PanelUi.small(), missing && item.isMandatory() ? PanelUi.WARNING
				: PanelUi.DIM, TEXT_WIDTH));
		}

		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setOpaque(false);
		JPanel iconHolder = new JPanel(new BorderLayout());
		iconHolder.setOpaque(false);
		iconHolder.add(icon, BorderLayout.NORTH);
		row.add(iconHolder, BorderLayout.WEST);
		row.add(text, BorderLayout.CENTER);
		return row;
	}
}
