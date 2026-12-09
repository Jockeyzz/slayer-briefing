package com.slayercompanion.ui.panel;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.GearAdvice;
import com.slayercompanion.combat.CombatAssumptions;
import com.slayercompanion.combat.DpsResult;
import com.slayercompanion.combat.Potion;
import com.slayercompanion.combat.Prayer;
import com.slayercompanion.data.CombatStyle;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.gear.ExcludedItem;
import com.slayercompanion.gear.StyleLoadout;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import lombok.Value;
import net.runelite.client.ui.ColorScheme;

/** Recommended gear per combat style from owned items, best style preselected; DPS figures and their assumptions. */
class GearSection extends Section<GearSection.Part>
{
	/** Equipment-screen layout: rows of (left, middle, right); null = no slot there. */
	private static final EquipmentSlot[][] LAYOUT = {
		{null, EquipmentSlot.HEAD, null},
		{EquipmentSlot.CAPE, EquipmentSlot.NECK, EquipmentSlot.AMMO},
		{EquipmentSlot.WEAPON, EquipmentSlot.BODY, EquipmentSlot.SHIELD},
		{null, EquipmentSlot.LEGS, null},
		{EquipmentSlot.HANDS, EquipmentSlot.FEET, EquipmentSlot.RING},
	};
	static final int SLOT_WIDTH = 40;
	static final int SLOT_HEIGHT = 36;
	private static final int SLOT_GAP = 4;
	private static final int LIST_LIMIT = 3;

	@Value
	static class Part
	{
		TaskKey task;
		GearAdvice gear;
	}

	private final ItemIcons icons;
	private final JPanel tabs = new JPanel(new GridLayout(1, 0, 4, 0));
	private final JPanel content = PanelUi.column(PanelUi.ROW_GAP);
	private Part part;
	private Optional<TaskKey> selectedFor = Optional.empty();
	private Optional<CombatStyle> selected = Optional.empty();
	/** True once the player clicked a tab for the current task; until then the tab follows the best style. */
	private boolean playerChose;

	GearSection(ItemIcons icons)
	{
		this.icons = icons;
		tabs.setOpaque(false);
	}

	/** The style whose loadout is shown; empty when there is none. */
	Optional<CombatStyle> getSelected()
	{
		return selected;
	}

	/** EDT only; as a click on the style's tab. */
	void select(CombatStyle style)
	{
		PanelUi.assertEdt();
		if (part == null || !part.getGear().getResult().forStyle(style).isPresent())
		{
			return;
		}
		selected = Optional.of(style);
		playerChose = true;
		refresh();
		revalidate();
		repaint();
	}

	@Override
	protected void build(Part p)
	{
		part = p;
		GearAdvice gear = p.getGear();
		// The tab follows the best style (which changes when the bank is opened or the config changes) until the
		// player clicks one; that choice is kept for the rest of the task while the style still has a loadout.
		if (!selectedFor.equals(Optional.of(p.getTask())) || !selected.flatMap(s -> gear.getResult().forStyle(s))
			.isPresent())
		{
			playerChose = false;
		}
		if (!playerChose)
		{
			selected = gear.bestStyle();
		}
		selectedFor = Optional.of(p.getTask());

		add(PanelUi.title("Recommended gear"));
		add(tabs);
		add(content);
		refresh();
	}

	private void refresh()
	{
		GearAdvice gear = part.getGear();
		tabs.removeAll();
		for (CombatStyle style : CombatStyle.values())
		{
			gear.getResult().forStyle(style).ifPresent(l -> tabs.add(tab(style, l, gear)));
		}
		tabs.setVisible(tabs.getComponentCount() > 0);

		content.removeAll();
		Optional<StyleLoadout> shown = selected.flatMap(s -> gear.getResult().forStyle(s));
		if (shown.isPresent())
		{
			loadout(shown.get());
		}
		else
		{
			content.add(PanelUi.wrapped("Nothing you own can damage it.", PanelUi.small(), PanelUi.WARNING,
				PanelUi.WIDTH));
		}
		assumptions(gear);
		excluded(gear.getResult().getExcluded());
	}

	private JComponent tab(CombatStyle style, StyleLoadout loadout, GearAdvice gear)
	{
		boolean isSelected = selected.equals(Optional.of(style));
		boolean isBest = gear.bestStyle().equals(Optional.of(style));
		JPanel t = PanelUi.column(0);
		t.setOpaque(true);
		t.setBackground(isSelected ? ColorScheme.DARKER_GRAY_COLOR : ColorScheme.DARK_GRAY_COLOR);
		t.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 1, 0, isSelected ? PanelUi.ACCENT : ColorScheme.MEDIUM_GRAY_COLOR),
			new EmptyBorder(3, 0, 3, 0)));
		JLabel name = PanelUi.label(PanelModel.words(style.name()), PanelUi.small(),
			isSelected ? PanelUi.HEADING : PanelUi.DIM);
		name.setHorizontalAlignment(JLabel.CENTER);
		JLabel dps = PanelUi.label(isBest ? "Best " + dps(loadout.getDps()) : dps(loadout.getDps()), PanelUi.small(),
			isBest ? PanelUi.ACCENT : PanelUi.DIM);
		dps.setHorizontalAlignment(JLabel.CENTER);
		t.add(name);
		t.add(dps);
		t.setToolTipText(PanelModel.words(style.name()) + ": " + dps(loadout.getDps()) + " damage per second");
		t.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				select(style);
			}
		});
		return t;
	}

	private void loadout(StyleLoadout l)
	{
		JPanel grid = new JPanel(new GridLayout(LAYOUT.length, 3, SLOT_GAP, SLOT_GAP));
		grid.setOpaque(false);
		for (EquipmentSlot[] row : LAYOUT)
		{
			for (EquipmentSlot slot : row)
			{
				grid.add(slot == null ? spacer() : slot(slot, l));
			}
		}
		JPanel centred = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 4));
		centred.setOpaque(false);
		centred.add(grid);
		content.add(centred);

		String weapon = l.getLoadout().weapon().map(EquipmentItem::getName).orElse("Unarmed");
		content.add(PanelUi.wrapped(weapon, PanelUi.regular(), PanelUi.HEADING, PanelUi.WIDTH));
		// When casting, the weapon's own style does not matter to the player; the spell does.
		String how = l.getLoadout().getSpell().map(s -> "Cast " + s.getName())
			.orElseGet(() -> l.getLoadout().getStyle().getName() + " (" + PanelModel.words(
				l.getLoadout().getStyle().getAttackType().name()) + ")");
		content.add(PanelUi.wrapped(how, PanelUi.small(), PanelUi.TEXT, PanelUi.WIDTH));

		DpsResult d = l.getDps();
		if (!d.isSupported())
		{
			content.add(PanelUi.wrapped("Not calculated: " + d.getUnsupportedReason().get(), PanelUi.small(),
				PanelUi.DIM, PanelUi.WIDTH));
			return;
		}
		JPanel stats = new JPanel(new GridLayout(2, 2, 6, 0));
		stats.setOpaque(false);
		stats.add(stat("DPS", dps(d)));
		stats.add(stat("Max hit", Integer.toString(d.getMaxHit())));
		stats.add(stat("Accuracy", String.format(Locale.ROOT, "%.0f%%", d.getAccuracy() * 100)));
		stats.add(stat("Speed", String.format(Locale.ROOT, "%.1fs", d.getAttackSpeedTicks() * 0.6)));
		content.add(stats);
	}

	private JComponent slot(EquipmentSlot slot, StyleLoadout l)
	{
		JLabel cell = new JLabel();
		cell.setOpaque(true);
		cell.setBackground(PanelUi.SLOT);
		cell.setHorizontalAlignment(JLabel.CENTER);
		cell.setPreferredSize(new Dimension(SLOT_WIDTH, SLOT_HEIGHT));
		Optional<EquipmentItem> item = l.getLoadout().item(slot);
		if (item.isPresent())
		{
			icons.apply(cell, item.get().getId(), item.get().getName());
			String why = l.getNotes().get(slot);
			cell.setToolTipText("<html><b>" + escape(item.get().getName()) + "</b>"
				+ (why == null || why.isEmpty() ? "" : "<br>" + escape(why)) + "</html>");
			cell.getAccessibleContext().setAccessibleName(item.get().getName());
		}
		else
		{
			cell.setToolTipText(PanelModel.words(slot.name()) + ": nothing better owned");
		}
		return cell;
	}

	private static JComponent spacer()
	{
		JPanel p = new JPanel();
		p.setOpaque(false);
		p.setPreferredSize(new Dimension(SLOT_WIDTH, SLOT_HEIGHT));
		return p;
	}

	private static JPanel stat(String label, String value)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(PanelUi.label(label, PanelUi.small(), PanelUi.DIM), BorderLayout.WEST);
		p.add(PanelUi.label(value, PanelUi.small(), PanelUi.HEADING), BorderLayout.EAST);
		return p;
	}

	private void assumptions(GearAdvice gear)
	{
		content.add(PanelUi.wrapped(assumptionText(gear.getAssumptions()), PanelUi.small(), PanelUi.DIM,
			PanelUi.WIDTH));
		if (!gear.isOnTask())
		{
			content.add(PanelUi.wrapped("Outside the assigned area: no slayer helmet bonus.", PanelUi.small(),
				PanelUi.DIM, PanelUi.WIDTH));
		}
	}

	/** "DPS assumes no potions or prayers." / "DPS assumes Super combat, Piety." */
	static String assumptionText(CombatAssumptions a)
	{
		List<String> parts = new ArrayList<>();
		for (Potion p : a.getPotions())
		{
			parts.add(PanelModel.words(p.name()));
		}
		for (Prayer p : a.getPrayers())
		{
			parts.add(PanelModel.words(p.name()));
		}
		return parts.isEmpty() ? "DPS assumes no potions or prayers." : "DPS assumes " + String.join(", ", parts) + ".";
	}

	private void excluded(ImmutableList<ExcludedItem> excluded)
	{
		list("Not used, needs charges or repair: ", excluded, ExcludedItem.Reason.NEEDS_CHARGES_OR_REPAIR);
		list("Not used, requirements unclear: ", excluded, ExcludedItem.Reason.UNKNOWN_REQUIREMENTS);
	}

	private void list(String prefix, ImmutableList<ExcludedItem> excluded, ExcludedItem.Reason reason)
	{
		List<String> names = excluded.stream().filter(e -> e.getReason() == reason).map(ExcludedItem::getName)
			.distinct().collect(Collectors.toList());
		if (names.isEmpty())
		{
			return;
		}
		String shown = String.join(", ", names.subList(0, Math.min(LIST_LIMIT, names.size())));
		if (names.size() > LIST_LIMIT)
		{
			shown += " and " + (names.size() - LIST_LIMIT) + " more";
		}
		content.add(PanelUi.wrapped(prefix + shown + ".", PanelUi.small(), PanelUi.DIM, PanelUi.WIDTH));
	}

	private static String dps(DpsResult d)
	{
		return String.format(Locale.ROOT, "%.2f", d.getDps());
	}

	static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
