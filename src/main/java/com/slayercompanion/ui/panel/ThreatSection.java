package com.slayercompanion.ui.panel;

import com.slayercompanion.advice.ThreatSummary;
import java.awt.image.BufferedImage;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import net.runelite.client.game.AlternateSprites;
import net.runelite.client.util.ImageUtil;

/** What the monster attacks with, plainly stated. Never which prayer to use (Jagex's third-party client guidelines). */
class ThreatSection extends Section<ThreatSummary>
{
	static final int LABEL_WIDTH = 50;

	private final ImageIcon poisonIcon = icon(AlternateSprites.POISON_HEART);
	private final ImageIcon venomIcon = icon(AlternateSprites.VENOM_HEART);
	private final ImageIcon diseaseIcon = icon(AlternateSprites.DISEASE_HEART);

	@Override
	protected void build(ThreatSummary t)
	{
		add(PanelUi.row(PanelUi.title("Threat"), PanelUi.label(t.getMonsterName(), PanelUi.small(), PanelUi.DIM)));
		String styles = t.getAttackStyles().isEmpty() ? "unknown" : String.join(", ", t.getAttackStyles());
		int valueWidth = PanelUi.WIDTH - LABEL_WIDTH - 4;
		add(PanelUi.fact("Attacks", PanelUi.wrapped(styles, PanelUi.small(), PanelUi.TEXT, valueWidth), LABEL_WIDTH));
		add(PanelUi.fact("Max hit", PanelUi.wrapped(t.getMaxHit(), PanelUi.small(), PanelUi.TEXT, valueWidth),
			LABEL_WIDTH));
		add(PanelUi.fact("Poison", poison(t), LABEL_WIDTH));
	}

	private JLabel poison(ThreatSummary t)
	{
		switch (t.getPoison())
		{
			case POISON:
				return withIcon("Poisonous", poisonIcon);
			case VENOM:
				return withIcon("Venomous", venomIcon);
			case DISEASE:
				return withIcon("Causes disease", diseaseIcon);
			case NONE:
				return PanelUi.label("No", PanelUi.small(), PanelUi.TEXT);
			default:
				return PanelUi.label("unknown", PanelUi.small(), PanelUi.DIM);
		}
	}

	private static JLabel withIcon(String text, ImageIcon icon)
	{
		JLabel l = PanelUi.label(text, PanelUi.small(), PanelUi.TEXT);
		l.setIcon(icon);
		l.setIconTextGap(4);
		return l;
	}

	private static ImageIcon icon(String resource)
	{
		BufferedImage img = ImageUtil.loadImageResource(AlternateSprites.class, resource);
		return new ImageIcon(img);
	}
}
