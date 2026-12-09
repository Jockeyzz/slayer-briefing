package com.slayercompanion.ui.overlay;

import com.google.common.collect.ImmutableList;
import com.slayercompanion.advice.AdviceFixtures;
import com.slayercompanion.advice.AdviceOptions;
import com.slayercompanion.advice.AdviceService;
import com.slayercompanion.advice.TaskAdvice;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.task.SlayerTask;
import java.util.Map;
import java.util.function.UnaryOperator;
import lombok.Value;
import net.runelite.api.gameval.ItemID;

/**
 * The overlay states from docs/DESIGN.md, each built from real advice (AdviceService + archetype fixtures), so the
 * snapshots and structural tests show what players would see.
 */
public final class OverlayStates
{
	@Value
	public static class State
	{
		String name;
		/** What the state demonstrates, printed on the contact sheet. */
		String caption;
		TaskAdvice advice;
	}

	private OverlayStates()
	{
	}

	public static ImmutableList<State> all()
	{
		GameData data = TestGameData.get();
		AdviceService service = new AdviceService(data);
		Archetype mid = Archetypes.midMain();
		Archetype maxed = Archetypes.maxedMain();
		OwnedItems midWithTalisman = withItems(mid.getItems(), b -> b.add(ItemStorage.BANK, ItemID.XERIC_TALISMAN, 1));
		OwnedItems midNoBank = withoutBank(mid.getItems());

		ImmutableList.Builder<State> out = ImmutableList.builder();
		out.add(new State("normal", "normal (mid-main + Xeric's talisman)",
			build(service, data, "Abyssal Demons", 142, mid, midWithTalisman)));
		out.add(new State("walk-inside", "route time without the dungeon walk",
			build(service, data, "Hill Giants", 87, mid, mid.getItems())));
		out.add(new State("long-names", "long task/location names, 4-digit count",
			build(service, data, "Custodian Stalkers", 1204, maxed, maxed.getItems())));
		out.add(new State("multi-style", "several attack styles",
			build(service, data, "Revenants", 35, maxed, maxed.getItems())));
		out.add(new State("poisonous", "poisonous monster",
			build(service, data, "Kalphites", 160, mid, mid.getItems())));
		out.add(new State("venomous", "venomous boss",
			build(service, data, "Zulrah", 12, maxed, maxed.getItems())));
		out.add(new State("no-weakness", "no meaningful weakness",
			build(service, data, "Rats", 20, mid, mid.getItems())));
		out.add(new State("bank-never-scanned", "bank never scanned",
			build(service, data, "Hill Giants", 87, mid, midNoBank)));
		out.add(new State("mandatory-missing", "mandatory item missing",
			build(service, data, "Dust Devils", 130, mid, mid.getItems())));
		out.add(new State("no-route", "no teleport the player owns",
			build(service, data, "Abyssal Demons", 142, mid, mid.getItems())));
		out.add(new State("uncertain", "location could not be fully checked",
			build(service, data, "Cave Bugs", 25, mid, mid.getItems())));
		SlayerTask unknown = SlayerTask.builder().key(TaskKey.of(9001)).name("Shiny New Monsters").remaining(50).build();
		out.add(new State("unknown-task", "task not in the plugin's data",
			service.build(unknown, mid.getProfile(), mid.getItems(), AdviceOptions.DEFAULTS)));
		return out.build();
	}

	public static TaskAdvice build(AdviceService service, GameData data, String taskName, int remaining,
		Archetype archetype, OwnedItems owned)
	{
		SlayerTaskDef def = data.tasks().stream().filter(t -> t.getName().equals(taskName)).findFirst()
			.orElseThrow(() -> new IllegalArgumentException("no task " + taskName));
		SlayerTask a = AdviceFixtures.assigned(def);
		SlayerTask task = SlayerTask.builder().key(a.getKey()).name(a.getName()).definition(a.getDefinition())
			.remaining(remaining).initialAmount(a.getInitialAmount()).master(a.getMaster())
			.konarAreaId(a.getKonarAreaId()).build();
		return service.build(task, archetype.getProfile(), owned, AdviceOptions.DEFAULTS);
	}

	public static OwnedItems withItems(OwnedItems owned, UnaryOperator<OwnedItems.Builder> extra)
	{
		return extra.apply(copy(owned, true)).build();
	}

	public static OwnedItems withoutBank(OwnedItems owned)
	{
		return copy(owned, false).build();
	}

	private static OwnedItems.Builder copy(OwnedItems owned, boolean bank)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		if (bank)
		{
			owned.getBankCapturedAt().ifPresent(b::bankCapturedAt);
		}
		for (ItemStorage s : ItemStorage.values())
		{
			if (s == ItemStorage.BANK && (!bank || !owned.isBankKnown()))
			{
				continue;
			}
			b.seen(s);
			for (Map.Entry<Integer, Integer> e : owned.contents(s).entrySet())
			{
				b.add(s, e.getKey(), e.getValue());
			}
		}
		return b;
	}
}
