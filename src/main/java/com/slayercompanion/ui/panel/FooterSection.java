package com.slayercompanion.ui.panel;

import javax.swing.border.EmptyBorder;

/** When the bank was last seen, which data the advice comes from, and the wiki attribution its licence asks for. */
class FooterSection extends Section<PanelModel.Footer>
{
	private static final int LABEL_WIDTH = 70;

	FooterSection()
	{
		setBorder(new EmptyBorder(PanelUi.SECTION_GAP + 6, 0, 0, 0));
	}

	@Override
	protected void build(PanelModel.Footer f)
	{
		f.getBankScanned().ifPresent(b -> add(PanelUi.fact("Bank scanned", PanelUi.label(b, PanelUi.small(),
			PanelUi.DIM), LABEL_WIDTH)));
		f.getDataVersion().ifPresent(v -> add(PanelUi.fact("Data", PanelUi.wrapped(v, PanelUi.small(), PanelUi.DIM,
			PanelUi.WIDTH - LABEL_WIDTH - 4), LABEL_WIDTH)));
		add(PanelUi.wrapped("Game facts from the OSRS Wiki (CC BY-NC-SA 3.0).", PanelUi.small(), PanelUi.DIM,
			PanelUi.WIDTH));
	}
}
