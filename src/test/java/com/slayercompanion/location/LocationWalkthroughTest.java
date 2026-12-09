package com.slayercompanion.location;

import com.google.common.collect.ImmutableSet;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import com.slayercompanion.items.ItemStorage;
import com.slayercompanion.items.OwnedItems;
import com.slayercompanion.requirement.RequirementContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Writes {@code build/reports/locations/walkthrough.txt}: the advisor's answer for eleven curated tasks, for
 * mid-main (with a slayer ring) and maxed-main (slayer ring, Xeric's talisman, dramen staff, games necklace,
 * Rada's blessing 4, Trollheim teleport tablet, house fairy ring).
 * The fixtures own no teleport items, so these are added here. Reviewed by hand against the wiki.
 */
public class LocationWalkthroughTest
{
	private static final int[] TASKS = {42, 48, 46, 53, 95, 45, 18, 34, 90, 94, 111};

	@Test
	public void writeWalkthrough() throws IOException
	{
		GameData data = TestGameData.get();
		LocationAdvisor advisor = new LocationAdvisor(data);
		List<String> out = new ArrayList<>();
		Archetype mid = Archetypes.midMain();
		Archetype maxed = Archetypes.maxedMain();
		List<Integer> unreached = new ArrayList<>();
		for (int task : TASKS)
		{
			out.add("== " + data.tasks().stream().filter(t -> t.getKey().getId() == task).findFirst().get().getName());
			describe(out, "mid-main + slayer ring", advisor.advise(request(data, task, mid,
				with(mid, ItemID.SLAYER_RING_8), ImmutableSet.of())));
			LocationAdvice best = advisor.advise(request(data, task, maxed,
				with(maxed, ItemID.SLAYER_RING_8, ItemID.XERIC_TALISMAN, ItemID.DRAMEN_STAFF,
					ItemID.NECKLACE_OF_MINIGAMES_8, ItemID.ZEAH_BLESSING_ELITE, ItemID.NZONE_TELETAB_TROLLHEIM),
				ImmutableSet.of(Assumption.HOUSE_FAIRY_RING)));
			describe(out, "maxed-main + ring, talisman, staff, necklace, Rada's blessing, Trollheim tablet, house fairy ring", best);
			// Reachable, possibly uncertain: a fairy ring that needs an unreadable visit still counts here.
			if (best.getReachable().isEmpty())
			{
				unreached.add(task);
			}
		}
		Path path = Paths.get("build", "reports", "locations", "walkthrough.txt");
		Files.createDirectories(path.getParent());
		Files.write(path, out, StandardCharsets.UTF_8);
		assertTrue("maxed-main reaches every task; not: " + unreached, unreached.isEmpty());
	}

	private static LocationRequest request(GameData data, int task, Archetype who, OwnedItems owned,
		ImmutableSet<Assumption> assumptions)
	{
		return new LocationRequest(TaskKey.of(task), OptionalInt.empty(), Optional.empty(),
			new RequirementContext(who.getProfile(), owned, assumptions, data.runeSupply()), LocationOptions.DEFAULT);
	}

	private static void describe(List<String> out, String who, LocationAdvice advice)
	{
		out.add("  " + who + ":");
		for (LocationOption o : advice.getReachable())
		{
			String route = o.getBestRoute().map(r -> String.format(Locale.ROOT, "%s ~%.0fs%s", r.getMethod().getName(),
				r.totalSeconds(), r.isEstimateComplete() ? "" : " + walk inside")).orElse("no route");
			out.add("    " + o.getReach() + " " + o.getLocation().getId() + " via " + route
				+ (o.getMissing().isEmpty() ? "" : "  " + o.getMissing()));
		}
		for (LocationOption o : advice.getUnreachable())
		{
			out.add("    UNREACHABLE " + o.getLocation().getId() + "  " + o.getMissing());
		}
		advice.getNotes().forEach(n -> out.add("    note: " + n));
	}

	private static OwnedItems with(Archetype who, int... extraIds)
	{
		OwnedItems.Builder b = OwnedItems.builder();
		for (ItemStorage storage : ItemStorage.values())
		{
			for (Map.Entry<Integer, Integer> e : who.getItems().contents(storage).entrySet())
			{
				b.add(storage, e.getKey(), e.getValue());
			}
			b.seen(storage);
		}
		for (int id : extraIds)
		{
			b.add(ItemStorage.BANK, id, 1);
		}
		return b.build();
	}
}
