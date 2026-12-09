package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.slayercompanion.data.JsonDto.AmmoFile;
import com.slayercompanion.data.JsonDto.AmmoWeaponDto;
import com.slayercompanion.data.JsonDto.CategoryDto;
import com.slayercompanion.data.JsonDto.CombinationRuneDto;
import com.slayercompanion.data.JsonDto.EquipmentFile;
import com.slayercompanion.data.JsonDto.ItemDto;
import com.slayercompanion.data.JsonDto.KonarAreaDto;
import com.slayercompanion.data.JsonDto.LocationDto;
import com.slayercompanion.data.JsonDto.LocationsFile;
import com.slayercompanion.data.JsonDto.MasterDto;
import com.slayercompanion.data.JsonDto.MonsterDto;
import com.slayercompanion.data.JsonDto.MonstersFile;
import com.slayercompanion.data.JsonDto.RuneSourceDto;
import com.slayercompanion.data.JsonDto.RunesFile;
import com.slayercompanion.data.JsonDto.SpellDto;
import com.slayercompanion.data.JsonDto.SpellsFile;
import com.slayercompanion.data.JsonDto.SupplyDto;
import com.slayercompanion.data.JsonDto.TaskDto;
import com.slayercompanion.data.JsonDto.TaskInfoDto;
import com.slayercompanion.data.JsonDto.TaskInfoFile;
import com.slayercompanion.data.JsonDto.TasksFile;
import com.slayercompanion.data.JsonDto.TravelFile;
import com.slayercompanion.data.JsonDto.TravelMethodDto;
import com.slayercompanion.data.JsonDto.VersionFile;
import com.slayercompanion.data.JsonDto.WeaponStylesFile;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Reads the bundled JSON resources into a {@link GameData}. Pure: no client access, so it can run on any thread.
 */
@Singleton
public class GameDataLoader
{
	/** Opens a bundled data file by name, e.g. {@code monsters.json}; returns null if it does not exist. */
	public interface ResourceOpener
	{
		InputStream open(String fileName) throws IOException;
	}

	static final String RESOURCE_DIR = "/com/slayercompanion/data/";
	static final int SCHEMA_VERSION = 1;

	private final Gson gson;

	@Inject
	public GameDataLoader(Gson gson)
	{
		this.gson = gson;
	}

	/** Loads the data bundled with the plugin. */
	public GameData load()
	{
		return load(fileName -> GameDataLoader.class.getResourceAsStream(RESOURCE_DIR + fileName));
	}

	/**
	 * @throws DataLoadException naming the file and record when anything is missing or invalid
	 */
	public GameData load(ResourceOpener opener)
	{
		DataConverter convert = new DataConverter(gson);

		VersionFile versionFile = read(opener, "data-version.json", VersionFile.class);
		checkSchema(versionFile.schemaVersion, "data-version.json");
		Map<String, String> sources = DataConverter.req(versionFile.sources, "data-version.json", "sources");
		DataVersion version = new DataVersion(
			DataConverter.req(sources.get("dpsCalcCommit"), "data-version.json", "sources.dpsCalcCommit"),
			DataConverter.req(sources.get("cacheRelease"), "data-version.json", "sources.cacheRelease"),
			DataConverter.req(sources.get("wikiFetchedAt"), "data-version.json", "sources.wikiFetchedAt"),
			ImmutableMap.copyOf(DataConverter.req(versionFile.counts, "data-version.json", "counts")));

		MonstersFile monstersFile = read(opener, "monsters.json", MonstersFile.class);
		checkSchema(monstersFile.schemaVersion, "monsters.json");
		ImmutableList.Builder<Monster> monsters = ImmutableList.builder();
		List<MonsterDto> monsterDtos = DataConverter.req(monstersFile.monsters, "monsters.json", "monsters");
		for (int i = 0; i < monsterDtos.size(); i++)
		{
			MonsterDto m = DataConverter.req(monsterDtos.get(i), "monsters.json", "monsters[" + i + "]");
			monsters.add(convert.monster(m, "monsters.json monsters[" + i + "] (key=" + m.key + ")"));
		}

		TasksFile tasksFile = read(opener, "tasks.json", TasksFile.class);
		checkSchema(tasksFile.schemaVersion, "tasks.json");
		ImmutableList.Builder<SlayerTaskDef> tasks = ImmutableList.builder();
		List<TaskDto> taskDtos = DataConverter.req(tasksFile.tasks, "tasks.json", "tasks");
		for (int i = 0; i < taskDtos.size(); i++)
		{
			TaskDto t = DataConverter.req(taskDtos.get(i), "tasks.json", "tasks[" + i + "]");
			tasks.add(convert.task(t, "tasks.json tasks[" + i + "] (id=" + t.id + ", boss=" + t.bossSublistId + ")"));
		}
		ImmutableList.Builder<KonarArea> areas = ImmutableList.builder();
		List<KonarAreaDto> areaDtos = DataConverter.req(tasksFile.konarAreas, "tasks.json", "konarAreas");
		for (int i = 0; i < areaDtos.size(); i++)
		{
			KonarAreaDto a = DataConverter.req(areaDtos.get(i), "tasks.json", "konarAreas[" + i + "]");
			areas.add(convert.konarArea(a, "tasks.json konarAreas[" + i + "] (id=" + a.id + ")"));
		}
		ImmutableList.Builder<MasterInfo> masters = ImmutableList.builder();
		List<MasterDto> masterDtos = DataConverter.req(tasksFile.masters, "tasks.json", "masters");
		for (int i = 0; i < masterDtos.size(); i++)
		{
			MasterDto m = DataConverter.req(masterDtos.get(i), "tasks.json", "masters[" + i + "]");
			masters.add(convert.master(m, "tasks.json masters[" + i + "] (name=" + m.name + ")"));
		}

		EquipmentFile equipmentFile = read(opener, "equipment.json", EquipmentFile.class);
		checkSchema(equipmentFile.schemaVersion, "equipment.json");
		ImmutableList.Builder<EquipmentItem> items = ImmutableList.builder();
		List<ItemDto> itemDtos = DataConverter.req(equipmentFile.items, "equipment.json", "items");
		for (int i = 0; i < itemDtos.size(); i++)
		{
			ItemDto item = DataConverter.req(itemDtos.get(i), "equipment.json", "items[" + i + "]");
			items.add(convert.item(item, "equipment.json items[" + i + "] (id=" + item.id + ", " + item.name + ")"));
		}
		ImmutableMap.Builder<Integer, Integer> variants = ImmutableMap.builder();
		for (Map.Entry<String, Integer> v : DataConverter.req(equipmentFile.variants, "equipment.json", "variants")
			.entrySet())
		{
			variants.put(parseId(v.getKey(), "equipment.json variants"),
				DataConverter.req(v.getValue(), "equipment.json variants", v.getKey()));
		}

		WeaponStylesFile stylesFile = read(opener, "weapon-styles.json", WeaponStylesFile.class);
		checkSchema(stylesFile.schemaVersion, "weapon-styles.json");
		ImmutableList.Builder<WeaponCategory> categories = ImmutableList.builder();
		for (Map.Entry<String, CategoryDto> c : DataConverter.req(stylesFile.categories, "weapon-styles.json",
			"categories").entrySet())
		{
			String where = "weapon-styles.json categories." + c.getKey();
			categories.add(convert.weaponCategory(c.getKey(), DataConverter.req(c.getValue(), where, "category"), where));
		}

		SpellsFile spellsFile = read(opener, "spells.json", SpellsFile.class);
		checkSchema(spellsFile.schemaVersion, "spells.json");
		ImmutableList.Builder<Spell> spells = ImmutableList.builder();
		List<SpellDto> spellDtos = DataConverter.req(spellsFile.spells, "spells.json", "spells");
		for (int i = 0; i < spellDtos.size(); i++)
		{
			SpellDto s = DataConverter.req(spellDtos.get(i), "spells.json", "spells[" + i + "]");
			spells.add(convert.spell(s, "spells.json spells[" + i + "] (" + s.name + ")"));
		}

		AmmoFile ammoFile = read(opener, "ammo.json", AmmoFile.class);
		checkSchema(ammoFile.schemaVersion, "ammo.json");
		ImmutableList.Builder<AmmoRule> ammo = ImmutableList.builder();
		List<AmmoWeaponDto> ammoDtos = DataConverter.req(ammoFile.weapons, "ammo.json", "weapons");
		for (int i = 0; i < ammoDtos.size(); i++)
		{
			AmmoWeaponDto a = DataConverter.req(ammoDtos.get(i), "ammo.json", "weapons[" + i + "]");
			ammo.add(convert.ammoRule(a, "ammo.json weapons[" + i + "] (id=" + a.id + ", " + a.name + ")"));
		}

		RunesFile runesFile = read(opener, "runes.json", RunesFile.class);
		checkSchema(runesFile.schemaVersion, "runes.json");
		Map<Integer, ImmutableSet<Integer>> combos = new HashMap<>();
		List<CombinationRuneDto> comboDtos = DataConverter.req(runesFile.combinationRunes, "runes.json", "combinationRunes");
		for (int i = 0; i < comboDtos.size(); i++)
		{
			String where = "runes.json combinationRunes[" + i + "]";
			CombinationRuneDto c = DataConverter.req(comboDtos.get(i), where, "entry");
			if (combos.put(DataConverter.req(c.id, where, "id"),
				ImmutableSet.copyOf(DataConverter.req(c.counts, where, "counts"))) != null)
			{
				throw new DataLoadException(where + ": duplicate combination rune " + c.id);
			}
		}
		ImmutableMap<Integer, ImmutableSet<Integer>> comboMap = ImmutableMap.copyOf(combos);
		Map<Integer, ImmutableSet<Integer>> runeSources = new HashMap<>();
		List<RuneSourceDto> sourceDtos = DataConverter.req(runesFile.itemSources, "runes.json", "itemSources");
		for (int i = 0; i < sourceDtos.size(); i++)
		{
			String where = "runes.json itemSources[" + i + "]";
			RuneSourceDto r = DataConverter.req(sourceDtos.get(i), where, "entry");
			Set<Integer> provides = ImmutableSet.copyOf(DataConverter.req(r.provides, where, "provides"));
			if (runeSources.put(DataConverter.req(r.itemId, where, "itemId"),
				RuneSupplyData.expand(provides, comboMap)) != null)
			{
				throw new DataLoadException(where + ": duplicate item " + r.itemId);
			}
		}
		RuneSupplyData runeData = new RuneSupplyData(comboMap, ImmutableMap.copyOf(runeSources));

		TravelFile travelFile = read(opener, "travel.json", TravelFile.class);
		checkSchema(travelFile.schemaVersion, "travel.json");
		ImmutableList.Builder<TravelMethod> methods = ImmutableList.builder();
		List<TravelMethodDto> methodDtos = DataConverter.req(travelFile.methods, "travel.json", "methods");
		for (int i = 0; i < methodDtos.size(); i++)
		{
			TravelMethodDto m = DataConverter.req(methodDtos.get(i), "travel.json", "methods[" + i + "]");
			methods.add(convert.travelMethod(m, "travel.json methods[" + i + "] (" + m.id + ")"));
		}

		LocationsFile locationsFile = read(opener, "locations.json", LocationsFile.class);
		checkSchema(locationsFile.schemaVersion, "locations.json");
		ImmutableList.Builder<Location> locations = ImmutableList.builder();
		List<LocationDto> locationDtos = DataConverter.req(locationsFile.locations, "locations.json", "locations");
		for (int i = 0; i < locationDtos.size(); i++)
		{
			LocationDto l = DataConverter.req(locationDtos.get(i), "locations.json", "locations[" + i + "]");
			locations.add(convert.location(l, "locations.json locations[" + i + "] (" + l.id + ")"));
		}

		TaskInfoFile taskInfoFile = read(opener, "task-info.json", TaskInfoFile.class);
		checkSchema(taskInfoFile.schemaVersion, "task-info.json");
		ImmutableList.Builder<Supply> supplies = ImmutableList.builder();
		List<SupplyDto> supplyDtos = DataConverter.req(taskInfoFile.supplies, "task-info.json", "supplies");
		for (int i = 0; i < supplyDtos.size(); i++)
		{
			SupplyDto s = DataConverter.req(supplyDtos.get(i), "task-info.json", "supplies[" + i + "]");
			supplies.add(convert.supply(s, "task-info.json supplies[" + i + "] (" + s.id + ")"));
		}
		ImmutableList.Builder<TaskInfo> taskInfos = ImmutableList.builder();
		List<TaskInfoDto> infoDtos = DataConverter.req(taskInfoFile.tasks, "task-info.json", "tasks");
		for (int i = 0; i < infoDtos.size(); i++)
		{
			TaskInfoDto t = DataConverter.req(infoDtos.get(i), "task-info.json", "tasks[" + i + "]");
			taskInfos.add(convert.taskInfo(t, "task-info.json tasks[" + i + "] (id=" + t.taskId + ", boss="
				+ t.bossSublistId + ")"));
		}

		return new GameData(version, monsters.build(), tasks.build(), areas.build(), masters.build(), items.build(),
			buildVariants(variants), categories.build(), spells.build(), ammo.build(), runeData, locations.build(),
			methods.build(), taskInfos.build(), supplies.build());
	}

	private <T> T read(ResourceOpener opener, String fileName, Class<T> type)
	{
		try (InputStream in = opener.open(fileName))
		{
			if (in == null)
			{
				throw new DataLoadException(fileName + ": bundled data file not found");
			}
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				T parsed = gson.fromJson(reader, type);
				if (parsed == null)
				{
					throw new DataLoadException(fileName + ": file is empty");
				}
				return parsed;
			}
		}
		catch (JsonParseException e)
		{
			throw new DataLoadException(fileName + ": not valid JSON for its schema: " + e.getMessage(), e);
		}
		catch (IOException e)
		{
			throw new DataLoadException(fileName + ": could not be read: " + e.getMessage(), e);
		}
	}

	private static void checkSchema(Integer schemaVersion, String fileName)
	{
		if (schemaVersion == null || schemaVersion != SCHEMA_VERSION)
		{
			throw new DataLoadException(fileName + ": schemaVersion is " + schemaVersion + ", expected "
				+ SCHEMA_VERSION);
		}
	}

	private static int parseId(String raw, String where)
	{
		try
		{
			return Integer.parseInt(raw);
		}
		catch (NumberFormatException e)
		{
			throw new DataLoadException(where + ": key \"" + raw + "\" is not an item id", e);
		}
	}

	private static ImmutableMap<Integer, Integer> buildVariants(ImmutableMap.Builder<Integer, Integer> variants)
	{
		try
		{
			return variants.build();
		}
		catch (IllegalArgumentException e)
		{
			throw new DataLoadException("equipment.json variants: duplicate id (" + e.getMessage() + ")", e);
		}
	}
}
