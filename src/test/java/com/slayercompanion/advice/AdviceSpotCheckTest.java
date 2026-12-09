package com.slayercompanion.advice;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slayercompanion.data.EquipmentItem;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.SlayerTaskDef;
import com.slayercompanion.data.TaskItem;
import com.slayercompanion.data.TaskKey;
import com.slayercompanion.data.TestGameData;
import com.slayercompanion.fixtures.Archetype;
import com.slayercompanion.fixtures.Archetypes;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Spot-check oracle (TESTING.md layer 5): ~30 well-known tasks whose facts were read by hand from the wiki
 * ({@code src/test/resources/advice/spot-check.json}, every row with its URL), compared with the advice maxed-main
 * gets. The monster key is part of the row, so a change in which variant the advice picks shows up here first.
 */
public class AdviceSpotCheckTest
{
	private final GameData data = TestGameData.get();
	private final AdviceService service = new AdviceService(data);

	@Test
	public void adviceMatchesTheWiki() throws Exception
	{
		JsonObject doc;
		try (Reader r = new InputStreamReader(getClass().getResourceAsStream("/advice/spot-check.json"),
			StandardCharsets.UTF_8))
		{
			doc = TestGameData.gson().fromJson(r, JsonObject.class);
		}
		Archetype maxed = Archetypes.maxedMain();
		JsonArray rows = doc.getAsJsonArray("rows");
		assertTrue("at least 25 rows", rows.size() >= 25);
		List<String> failures = new ArrayList<>();
		for (JsonElement e : rows)
		{
			JsonObject row = e.getAsJsonObject();
			String[] task = row.get("task").getAsString().split("/");
			TaskKey key = task.length == 1 ? TaskKey.of(Integer.parseInt(task[0]))
				: TaskKey.boss(Integer.parseInt(task[0]), Integer.parseInt(task[1]));
			SlayerTaskDef def = data.task(key).orElseThrow(() -> new AssertionError("no task " + row));
			String where = row.get("name").getAsString() + " (" + row.get("monsterSource").getAsString() + ")";
			TaskAdvice advice = service.build(AdviceFixtures.assigned(def), maxed.getProfile(), maxed.getItems(),
				AdviceOptions.DEFAULTS);

			check(failures, where, "monster", row.get("monsterKey").getAsString(),
				advice.getMonster().map(m -> m.getKey()).orElse("none"));
			ThreatSummary threat = advice.getThreat().get();
			List<String> styles = new ArrayList<>();
			row.getAsJsonArray("attackStyles").forEach(s -> styles.add(s.getAsString()));
			check(failures, where, "attack styles", styles, threat.getAttackStyles());
			check(failures, where, "poison", row.get("poison").getAsString(), threat.getPoison().name());
			WeaknessSummary weakness = advice.getWeakness().get();
			String expectedElement = row.get("elementalWeakness").isJsonNull() ? "none"
				: row.getAsJsonObject("elementalWeakness").get("element").getAsString() + " "
				+ row.getAsJsonObject("elementalWeakness").get("percent").getAsInt();
			check(failures, where, "elemental weakness", expectedElement,
				weakness.getElemental().map(w -> w.getElement() + " " + w.getPercent()).orElse("none"));

			List<TaskItem> mandatory = advice.getTaskItems().stream().map(TaskItemStatus::getItem)
				.filter(TaskItem::isMandatory).collect(Collectors.toList());
			if (row.getAsJsonArray("mandatory").size() == 0)
			{
				check(failures, where, "no mandatory items", "[]",
					mandatory.stream().map(TaskItem::getLabel).collect(Collectors.toList()).toString());
			}
			for (JsonElement m : row.getAsJsonArray("mandatory"))
			{
				String name = m.getAsString();
				Optional<EquipmentItem> equipment = data.items().stream().filter(i -> i.getName().equals(name)).findFirst();
				boolean found = mandatory.stream().anyMatch(i -> equipment.isPresent()
					? i.getWornItemIds().contains(equipment.get().getCanonicalId())
						|| i.getCarriedItemIds().contains(equipment.get().getCanonicalId())
					: i.getLabel().contains(name));
				if (!found)
				{
					failures.add(where + ": mandatory " + name + " not in " + mandatory.stream().map(TaskItem::getLabel)
						.collect(Collectors.toList()));
				}
			}
		}
		assertEquals("spot-check mismatches", new ArrayList<String>(), failures);
	}

	private static void check(List<String> failures, String where, String what, Object expected, Object actual)
	{
		if (!expected.equals(actual))
		{
			failures.add(where + ": " + what + " expected " + expected + " but was " + actual);
		}
	}
}
