package com.slayercompanion.data;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.UnaryOperator;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;

@Slf4j
public class GameDataLoaderTest
{
	private final GameDataLoader loader = new GameDataLoader(TestGameData.gson());

	@Test
	public void loadsBundledDataWithCountsFromDataVersion()
	{
		GameData data = TestGameData.get();
		DataVersion v = data.getVersion();
		assertEquals((int) v.getCounts().get("monsters"), data.monsters().size());
		assertEquals((int) v.getCounts().get("tasks"), data.tasks().size());
		assertEquals((int) v.getCounts().get("items"), data.items().size());
		assertEquals((int) v.getCounts().get("spells"), data.spells().size());
		assertEquals((int) v.getCounts().get("weaponCategories"), data.weaponCategories().size());
		assertEquals((int) v.getCounts().get("ammoWeapons"), data.ammoRuleCount());
	}

	@Test
	public void measuresLoadTime()
	{
		// First load in this JVM may include class loading; report the best of three warm loads too.
		long cold = timeLoad();
		long best = Long.MAX_VALUE;
		for (int i = 0; i < 3; i++)
		{
			best = Math.min(best, timeLoad());
		}
		log.info("GameData load: first {} ms, best warm {} ms", cold, best);
		System.out.println("GameData load: first " + cold + " ms, best warm " + best + " ms");
	}

	private long timeLoad()
	{
		long start = System.nanoTime();
		loader.load();
		return (System.nanoTime() - start) / 1_000_000;
	}

	@Test
	public void rejectsMissingField()
	{
		assertRejected("equipment.json", s -> s.replaceFirst("\"slot\": \"WEAPON\",", ""),
			"equipment.json items[", "\"slot\" is missing");
	}

	@Test
	public void rejectsAmmoRuleOnANonWeapon()
	{
		// Rune arrow (892) is an ammo-slot item, not a bow.
		assertRejected("ammo.json", s -> s.replaceFirst("\"id\": 839,", "\"id\": 892,"),
			"ammo.json weapon 892", "not a weapon");
	}

	@Test
	public void rejectsAmmoThatIsNotInTheAmmoSlot()
	{
		// Longbow (839) fires arrows; 4151 is the abyssal whip.
		assertRejected("ammo.json", s -> s.replaceFirst("\"ammoIds\": \\[\\s*882", "\"ammoIds\": [4151"),
			"ammo.json weapon", "not an ammo-slot item");
	}

	@Test
	public void rejectsRuneSourceThatIsNotEquipment()
	{
		assertRejected("runes.json", s -> s.replaceFirst("\"itemId\": 1381,", "\"itemId\": 556,"),
			"runes.json itemSources", "not an item in equipment.json");
	}

	@Test
	public void rejectsUnknownEnumValue()
	{
		assertRejected("monsters.json", s -> s.replaceFirst("\"poison\": \"NONE\"", "\"poison\": \"SOMETIMES\""),
			"monsters.json monsters[", "\"poison\" has unknown value \"SOMETIMES\"");
	}

	@Test
	public void rejectsUnknownRequirementType()
	{
		assertRejected("equipment.json", s -> s.replaceFirst("\"type\": \"skill\"", "\"type\": \"skil\""),
			"equipment.json items[", "unknown requirement type \"skil\"");
	}

	@Test
	public void rejectsTruncatedJson()
	{
		assertRejected("tasks.json", s -> s.substring(0, s.length() / 2), "tasks.json: not valid JSON");
	}

	@Test
	public void rejectsUnknownTravelMethod()
	{
		assertRejected("locations.json", s -> s.replaceFirst("\"methodId\": \"xerics-talisman-heart\"",
			"\"methodId\": \"no-such-method\""), "travel method \"no-such-method\" is not in travel.json");
	}

	@Test
	public void rejectsLocationMonsterOutsideItsTask()
	{
		assertRejected("locations.json", s -> s.replaceFirst("\"abyssal-demon#catacombs-of-kourend\"",
			"\"cow\""), "locations.json abyssal-demons/catacombs-of-kourend", "monster \"cow\" is not a monster of the task");
	}

	@Test
	public void rejectsUnknownAssumption()
	{
		assertRejected("travel.json", s -> s.replaceFirst("\"HOUSE_FAIRY_RING\"", "\"HOUSE_SPIRIT_TREE\""),
			"travel.json methods[", "assumption", "HOUSE_SPIRIT_TREE");
	}

	@Test
	public void rejectsDanglingMonsterReference()
	{
		assertRejected("tasks.json", s -> s.replaceFirst("\"abyssal-demon#standard\"", "\"no-such-monster\""),
			"tasks.json task 42 (Abyssal Demons)", "monster \"no-such-monster\" is not in monsters.json");
	}

	@Test
	public void rejectsDuplicateItemId()
	{
		assertRejected("equipment.json", s -> s.replaceFirst("\"id\": 4151,", "\"id\": 4153,"),
			"equipment.json: duplicate item id");
	}

	@Test
	public void rejectsWrongSchemaVersion()
	{
		assertRejected("spells.json", s -> s.replaceFirst("\"schemaVersion\": 1", "\"schemaVersion\": 2"),
			"spells.json: schemaVersion is 2, expected 1");
	}

	@Test
	public void rejectsMissingFile()
	{
		try
		{
			loader.load(name -> name.equals("weapon-styles.json") ? null : bundled(name));
			fail("expected DataLoadException");
		}
		catch (DataLoadException e)
		{
			assertThat(e.getMessage(), containsString("weapon-styles.json: bundled data file not found"));
		}
	}

	@Test
	public void providerDisablesAdviceWhenDataIsBroken()
	{
		GameDataLoader broken = new GameDataLoader(TestGameData.gson())
		{
			@Override
			public GameData load()
			{
				return load(name -> new ByteArrayInputStream("{".getBytes(StandardCharsets.UTF_8)));
			}
		};
		GameDataProvider provider = new GameDataProvider(broken);
		boolean[] called = {false};
		boolean[] failed = {false};
		provider.loadAsync(Runnable::run, () -> called[0] = true, () -> failed[0] = true);
		assertEquals(GameDataProvider.Status.FAILED, provider.getStatus());
		assertFalse(provider.get().isPresent());
		assertFalse(called[0]);
		assertTrue("the failure callback lets the UI say so", failed[0]);
	}

	@Test
	public void providerLoadsOnce()
	{
		GameDataProvider provider = new GameDataProvider(loader);
		int[] calls = {0};
		provider.loadAsync(Runnable::run, () -> calls[0]++);
		provider.loadAsync(Runnable::run, () -> calls[0]++);
		assertEquals(GameDataProvider.Status.LOADED, provider.getStatus());
		assertTrue(provider.get().isPresent());
		assertEquals(1, calls[0]);
	}

	private void assertRejected(String file, UnaryOperator<String> corrupt, String... expectedParts)
	{
		String original = read(file);
		String corrupted = corrupt.apply(original);
		if (corrupted.equals(original))
		{
			fail("corruption did not change " + file + "; the test's pattern no longer matches the data");
		}
		try
		{
			loader.load(name -> name.equals(file)
				? new ByteArrayInputStream(corrupted.getBytes(StandardCharsets.UTF_8)) : bundled(name));
			fail("expected DataLoadException for corrupted " + file);
		}
		catch (DataLoadException e)
		{
			for (String part : expectedParts)
			{
				assertThat(e.getMessage(), containsString(part));
			}
		}
	}

	private static InputStream bundled(String name)
	{
		return GameDataLoader.class.getResourceAsStream(GameDataLoader.RESOURCE_DIR + name);
	}

	private static String read(String name)
	{
		try (InputStream in = bundled(name))
		{
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException e)
		{
			throw new AssertionError(e);
		}
	}
}
