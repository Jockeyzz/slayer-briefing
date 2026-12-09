package com.slayercompanion.advice;

import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.EquipmentSlot;
import com.slayercompanion.gear.StyleLoadout;
import com.slayercompanion.location.LocationOption;
import com.slayercompanion.location.RouteOption;
import java.util.Locale;
import java.util.Map;

/** Renders a {@link TaskAdvice} as readable text for the advice report (build/reports/advice/). */
final class AdviceText
{
	private AdviceText()
	{
	}

	static String render(TaskAdvice a)
	{
		StringBuilder sb = new StringBuilder();
		TaskHeader h = a.getHeader();
		sb.append("== ").append(h.getTaskName()).append(" [").append(h.getTask()).append("] x").append(h.getRemaining())
			.append(h.getMasterName().map(m -> " from " + m).orElse(""))
			.append(h.getKonarArea().map(k -> " in " + k).orElse("")).append(a.isIronman() ? " (ironman)" : "")
			.append('\n');
		a.getMonster().ifPresent(m -> sb.append("  monster   ").append(m.getKey()).append(" (combat ")
			.append(m.getCombatLevel()).append(")\n"));
		a.getLocation().ifPresent(l ->
		{
			if (l.getChosen().isPresent())
			{
				LocationOption o = l.getChosen().get();
				sb.append("  location  ").append(o.getLocation().getName()).append(" [").append(o.getReach()).append(']');
				if (l.getRoute().isPresent())
				{
					RouteOption r = l.getRoute().get();
					sb.append(" via ").append(r.getMethod().getName());
					if (r.isTimed())
					{
						sb.append(String.format(Locale.ROOT, " ~%.0fs", r.totalSeconds()))
							.append(r.isEstimateComplete() ? "" : " + walk inside");
					}
				}
				sb.append(l.isCannonSuggested() ? " [cannon]" : "").append(l.isBurstSuggested() ? " [burst]" : "")
					.append('\n');
				l.getCaveats().forEach(c -> sb.append("    caveat: ").append(c).append('\n'));
			}
			sb.append("  others    ").append(l.alternatives().size()).append(" reachable, ")
				.append(l.getAdvice().getUnreachable().size()).append(" unreachable\n");
		});
		a.getThreat().ifPresent(t -> sb.append("  attacks   ").append(t.getAttackStyles().isEmpty() ? "unknown"
			: String.join(", ", t.getAttackStyles())).append("; poison ").append(t.getPoison()).append("; max hit ")
			.append(t.getMaxHit()).append('\n'));
		a.getWeakness().ifPresent(w -> sb.append("  weakness  ")
			.append(w.isMeaningful() ? String.join(", ", w.weakestNames()) : "none meaningful")
			.append(w.getElemental().map(e -> "; " + e.getElement() + " " + e.getPercent() + "%").orElse(""))
			.append('\n'));
		a.getGear().ifPresent(g ->
		{
			sb.append("  best      ").append(g.bestStyle().map(Enum::name).orElse("none"))
				.append(g.isOnTask() ? "" : " (off task)").append('\n');
			for (Map.Entry<?, StyleLoadout> e : g.getResult().getByStyle().entrySet())
			{
				StyleLoadout s = e.getValue();
				sb.append(String.format(Locale.ROOT, "    %-6s %.2f dps max %d  ", e.getKey(), s.getDps().getDps(),
					s.getDps().getMaxHit()));
				sb.append(s.getLoadout().weapon().map(EquipmentItem::getName).orElse("unarmed"));
				s.getLoadout().getSpell().ifPresent(sp -> sb.append(" casting ").append(sp.getName()));
				s.getLoadout().item(EquipmentSlot.AMMO).ifPresent(am -> sb.append(" + ").append(am.getName()));
				s.getLoadout().item(EquipmentSlot.HEAD).ifPresent(hd -> sb.append(" | head ").append(hd.getName()));
				s.getLoadout().item(EquipmentSlot.SHIELD).ifPresent(sh -> sb.append(" | shield ").append(sh.getName()));
				sb.append('\n');
			}
		});
		for (TaskItemStatus s : a.getTaskItems())
		{
			sb.append("  need      ").append(s.getItem().getRole()).append(' ').append(s.getItem().getLabel())
				.append(": ").append(s.getStatus()).append('\n');
		}
		for (InventoryItem i : a.getInventory())
		{
			sb.append("  bring     ").append(i.getCategory()).append(' ').append(i.getLabel())
				.append(i.getQuantity().map(q -> " (" + q + ")").orElse("")).append(": ").append(i.getOwnership())
				.append(i.isMandatory() ? " [mandatory]" : "").append('\n');
		}
		a.getTips().forEach(t -> sb.append("  tip       ").append(t.getText()).append('\n'));
		a.getWarnings().forEach(w -> sb.append("  WARNING   ").append(w.getKind()).append(": ").append(w.getText())
			.append('\n'));
		return sb.toString();
	}
}
