package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSortedMap;
import com.slayercompanion.data.SlayerTaskDef.MasterAssignment;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.QuestRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.SlayerUnlockRequirement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.runelite.api.Quest;

/**
 * All bundled game data, immutable and indexed. Built once by {@link GameDataLoader}; safe to share between threads.
 * The constructor checks every cross-reference, so lookups that the data promises (a task's monsters, an item's
 * weapon category) never dangle.
 */
public final class GameData
{
	private final DataVersion version;
	private final ImmutableMap<String, Monster> monstersByKey;
	private final ImmutableMap<Integer, ImmutableList<Monster>> monstersByNpcId;
	private final ImmutableSortedMap<TaskKey, SlayerTaskDef> tasks;
	private final ImmutableMap<SlayerMaster, ImmutableList<SlayerTaskDef>> tasksByMaster;
	private final ImmutableMap<Integer, KonarArea> konarAreas;
	private final ImmutableMap<SlayerMaster, MasterInfo> masters;
	private final ImmutableMap<Integer, SlayerMaster> mastersByGameId;
	private final ImmutableMap<Integer, EquipmentItem> items;
	private final ImmutableMap<Integer, Integer> variants;
	private final ImmutableMap<EquipmentSlot, ImmutableList<EquipmentItem>> itemsBySlot;
	private final ImmutableMap<String, WeaponCategory> weaponCategories;
	private final ImmutableMap<String, Spell> spells;
	private final ImmutableMap<String, SlayerUnlockRequirement> slayerUnlocksByGameval;
	private final ImmutableSet<Quest> referencedQuests;
	private final ImmutableMap<Integer, AmmoRule> ammoRules;
	private final RuneSupplyData runeSupply;
	private final ImmutableMap<String, Location> locations;
	private final ImmutableMap<TaskKey, ImmutableList<Location>> locationsByTask;
	private final ImmutableMap<String, TravelMethod> travelMethods;
	private final ImmutableMap<TaskKey, TaskInfo> taskInfo;
	private final ImmutableMap<String, Supply> supplies;

	GameData(DataVersion version, List<Monster> monsters, List<SlayerTaskDef> tasks, List<KonarArea> konarAreas,
		List<MasterInfo> masters, List<EquipmentItem> items, Map<Integer, Integer> variants,
		List<WeaponCategory> weaponCategories, List<Spell> spells, List<AmmoRule> ammoRules,
		RuneSupplyData runeSupply, List<Location> locations, List<TravelMethod> travelMethods,
		List<TaskInfo> taskInfo, List<Supply> supplies)
	{
		this.version = version;
		this.monstersByKey = unique(monsters, Monster::getKey, "monsters.json", "monster key");
		this.konarAreas = unique(konarAreas, KonarArea::getId, "tasks.json", "Konar area id");
		this.masters = unique(masters, MasterInfo::getMaster, "tasks.json", "master");
		this.items = unique(items, EquipmentItem::getId, "equipment.json", "item id");
		this.weaponCategories = unique(weaponCategories, WeaponCategory::getKey, "weapon-styles.json", "category");
		this.spells = unique(spells, Spell::getName, "spells.json", "spell name");
		this.ammoRules = unique(ammoRules, AmmoRule::getWeaponId, "ammo.json", "weapon id");
		this.runeSupply = runeSupply;
		this.locations = unique(locations, Location::getId, "locations.json", "location id");
		this.travelMethods = unique(travelMethods, TravelMethod::getId, "travel.json", "method id");
		Map<TaskKey, List<Location>> byTask = new LinkedHashMap<>();
		for (Location l : locations)
		{
			byTask.computeIfAbsent(l.getTask(), k -> new ArrayList<>()).add(l);
		}
		this.locationsByTask = freeze(byTask);
		this.variants = ImmutableMap.copyOf(variants);
		this.tasks = ImmutableSortedMap.copyOf(unique(tasks, SlayerTaskDef::getKey, "tasks.json", "task"));
		List<TaskInfo> canonicalInfo = new ArrayList<>();
		for (TaskInfo t : taskInfo)
		{
			canonicalInfo.add(canonical(t));
		}
		this.taskInfo = unique(canonicalInfo, TaskInfo::getTask, "task-info.json", "task");
		List<Supply> canonicalSupplies = new ArrayList<>();
		for (Supply sp : supplies)
		{
			canonicalSupplies.add(new Supply(sp.getId(), sp.getLabel(), sp.getReason(), canonicalIds(sp.getItemIds()),
				sp.getRequirements(), sp.getSource()));
		}
		this.supplies = unique(canonicalSupplies, Supply::getId, "task-info.json", "supply id");

		Map<Integer, List<Monster>> byNpc = new LinkedHashMap<>();
		for (Monster m : monsters)
		{
			for (int npcId : m.getNpcIds())
			{
				byNpc.computeIfAbsent(npcId, k -> new ArrayList<>()).add(m);
			}
		}
		this.monstersByNpcId = freeze(byNpc);

		ImmutableMap.Builder<Integer, SlayerMaster> byGameId = ImmutableMap.builder();
		for (MasterInfo m : masters)
		{
			m.getGameId().ifPresent(id -> byGameId.put(id, m.getMaster()));
		}
		this.mastersByGameId = buildUnique(byGameId, "tasks.json", "master game id");

		Map<SlayerMaster, List<SlayerTaskDef>> byMaster = new LinkedHashMap<>();
		for (SlayerTaskDef t : this.tasks.values())
		{
			for (MasterAssignment a : t.getMasters())
			{
				byMaster.computeIfAbsent(a.getMaster(), k -> new ArrayList<>()).add(t);
			}
		}
		this.tasksByMaster = freeze(byMaster);

		Map<EquipmentSlot, List<EquipmentItem>> bySlot = new LinkedHashMap<>();
		for (EquipmentItem i : items)
		{
			bySlot.computeIfAbsent(i.getSlot(), k -> new ArrayList<>()).add(i);
		}
		this.itemsBySlot = freeze(bySlot);

		Map<String, SlayerUnlockRequirement> unlocks = new HashMap<>();
		for (SlayerTaskDef t : this.tasks.values())
		{
			collectUnlocks(t.getOtherRequirements(), unlocks);
			t.getExtension().ifPresent(e -> collectUnlocks(ImmutableList.of(e.getUnlock()), unlocks));
			for (MasterAssignment a : t.getMasters())
			{
				a.getUnlock().ifPresent(u -> collectUnlocks(ImmutableList.of(u), unlocks));
			}
		}
		for (KonarArea a : konarAreas)
		{
			collectUnlocks(a.getRequirements(), unlocks);
		}
		for (TaskInfo t : taskInfo)
		{
			for (TaskItem i : t.getItems())
			{
				i.getAutoUnlock().ifPresent(u -> collectUnlocks(ImmutableList.of(u), unlocks));
			}
		}
		this.slayerUnlocksByGameval = ImmutableMap.copyOf(unlocks);

		Set<Quest> quests = EnumSet.noneOf(Quest.class);
		for (SlayerTaskDef t : this.tasks.values())
		{
			collectQuests(t.getOtherRequirements(), quests);
		}
		for (KonarArea a : konarAreas)
		{
			collectQuests(a.getRequirements(), quests);
		}
		for (EquipmentItem i : items)
		{
			if (i.getRequirements().isKnown())
			{
				collectQuests(i.getRequirements().get(), quests);
			}
		}
		for (Spell sp : spells)
		{
			collectQuests(sp.getRequirements(), quests);
		}
		for (Location l : locations)
		{
			collectQuests(l.getRequirements(), quests);
		}
		for (TravelMethod m : travelMethods)
		{
			collectQuests(m.getRequirements(), quests);
		}
		for (Supply sp : supplies)
		{
			collectQuests(sp.getRequirements(), quests);
		}
		for (TaskInfo t : taskInfo)
		{
			for (TaskItem i : t.getItems())
			{
				i.getExemptBy().ifPresent(r -> collectQuests(ImmutableList.of(r), quests));
			}
		}
		this.referencedQuests = ImmutableSet.copyOf(quests);

		checkReferences();
	}

	/** Equipment ids mapped to their stat-canonical record, matching how owned items are stored; other ids unchanged. */
	private ImmutableList<Integer> canonicalIds(List<Integer> ids)
	{
		Set<Integer> out = new LinkedHashSet<>();
		for (int id : ids)
		{
			out.add(equipment(id).map(EquipmentItem::getCanonicalId).orElse(id));
		}
		return ImmutableList.copyOf(out);
	}

	private TaskInfo canonical(TaskInfo t)
	{
		ImmutableList.Builder<TaskItem> items = ImmutableList.builder();
		for (TaskItem i : t.getItems())
		{
			items.add(new TaskItem(i.getId(), i.getRole(), i.getLabel(), i.getReason(), canonicalIds(i.getWornItemIds()),
				canonicalIds(i.getCarriedItemIds()), i.getQuantity(), i.getMonsterKeys(), i.getExemptBy(),
				i.getAutoUnlock(), i.getSource()));
		}
		return new TaskInfo(t.getTask(), t.getName(), items.build(), t.getNotes(), t.getSource());
	}

	private void checkReferences()
	{
		for (TaskInfo info : taskInfo.values())
		{
			String where = "task-info.json " + info.getTask() + " (" + info.getName() + ")";
			SlayerTaskDef def = tasks.get(info.getTask());
			if (def == null)
			{
				throw new DataLoadException(where + ": task is not in tasks.json");
			}
			for (TaskItem i : info.getItems())
			{
				for (String key : i.getMonsterKeys())
				{
					if (!def.getMonsterKeys().contains(key))
					{
						throw new DataLoadException(where + " " + i.getId() + ": monster \"" + key
							+ "\" is not one of the task's monsters");
					}
				}
				for (int id : i.getWornItemIds())
				{
					if (!items.containsKey(id))
					{
						throw new DataLoadException(where + " " + i.getId() + ": worn item " + id
							+ " is not in equipment.json");
					}
				}
			}
		}
		for (String id : Supply.ALL)
		{
			if (!supplies.containsKey(id))
			{
				throw new DataLoadException("task-info.json: supply \"" + id + "\" is missing");
			}
		}
		for (SlayerTaskDef t : tasks.values())
		{
			String where = "tasks.json " + t.getKey() + " (" + t.getName() + ")";
			for (String key : t.getMonsterKeys())
			{
				if (!monstersByKey.containsKey(key))
				{
					throw new DataLoadException(where + ": monster \"" + key + "\" is not in monsters.json");
				}
			}
			if (t.getRepresentativeKey().isPresent() && !t.getMonsterKeys().contains(t.getRepresentativeKey().get()))
			{
				throw new DataLoadException(where + ": representative \"" + t.getRepresentativeKey().get()
					+ "\" is not one of the task's monsters");
			}
			for (MasterAssignment a : t.getMasters())
			{
				for (int areaId : a.getKonarAreaIds())
				{
					if (!konarAreas.containsKey(areaId))
					{
						throw new DataLoadException(where + ": Konar area " + areaId + " is not defined");
					}
				}
			}
		}
		for (Location l : locations.values())
		{
			checkLocation(l);
		}
		for (MasterInfo m : masters.values())
		{
			if (m.getSharesListOf().isPresent() && !masters.containsKey(m.getSharesListOf().get()))
			{
				throw new DataLoadException("tasks.json master " + m.getMaster() + ": sharesListOf "
					+ m.getSharesListOf().get() + " is not defined");
			}
		}
		for (EquipmentItem i : items.values())
		{
			String where = "equipment.json item " + i.getId() + " (" + i.getName() + ")";
			if (i.getWeaponCategory().isPresent() && !weaponCategories.containsKey(i.getWeaponCategory().get()))
			{
				throw new DataLoadException(where + ": weapon category \"" + i.getWeaponCategory().get()
					+ "\" is not in weapon-styles.json");
			}
			if (!items.containsKey(i.getCanonicalId()))
			{
				throw new DataLoadException(where + ": canonicalId " + i.getCanonicalId() + " is not an item");
			}
		}
		for (AmmoRule a : ammoRules.values())
		{
			String where = "ammo.json weapon " + a.getWeaponId();
			EquipmentItem weapon = items.get(a.getWeaponId());
			if (weapon == null || weapon.getSlot() != EquipmentSlot.WEAPON)
			{
				throw new DataLoadException(where + ": not a weapon in equipment.json");
			}
			for (int ammoId : a.getAmmoIds())
			{
				EquipmentItem ammo = items.get(ammoId);
				if (ammo == null || ammo.getSlot() != EquipmentSlot.AMMO)
				{
					throw new DataLoadException(where + ": ammo " + ammoId + " is not an ammo-slot item");
				}
			}
		}
		for (int itemId : runeSupply.getItemSources().keySet())
		{
			if (!items.containsKey(itemId))
			{
				throw new DataLoadException("runes.json itemSources: " + itemId + " is not an item in equipment.json");
			}
		}
		for (Map.Entry<Integer, Integer> v : variants.entrySet())
		{
			EquipmentItem record = items.get(v.getKey());
			if (record != null && record.getCanonicalId() != v.getValue())
			{
				throw new DataLoadException("equipment.json variants: " + v.getKey() + " maps to " + v.getValue()
					+ " but its item record says canonicalId " + record.getCanonicalId());
			}
			if (!items.containsKey(v.getValue()))
			{
				throw new DataLoadException("equipment.json variants: " + v.getKey() + " maps to unknown item "
					+ v.getValue());
			}
		}
	}

	public DataVersion getVersion()
	{
		return version;
	}

	// ---- monsters

	public Optional<Monster> monster(String key)
	{
		return Optional.ofNullable(monstersByKey.get(key));
	}

	public Collection<Monster> monsters()
	{
		return monstersByKey.values();
	}

	/** Monster versions that use this NPC id (usually one). */
	public List<Monster> monstersByNpcId(int npcId)
	{
		return monstersByNpcId.getOrDefault(npcId, ImmutableList.of());
	}

	// ---- tasks

	public Optional<SlayerTaskDef> task(TaskKey key)
	{
		return Optional.ofNullable(tasks.get(key));
	}

	/** Every task, sorted by id then boss sub-list. */
	public Collection<SlayerTaskDef> tasks()
	{
		return tasks.values();
	}

	/** Tasks the master assigns directly (for Steve and Kuradal, see {@link MasterInfo#getSharesListOf()}). */
	public List<SlayerTaskDef> tasksAssignedBy(SlayerMaster master)
	{
		return tasksByMaster.getOrDefault(master, ImmutableList.of());
	}

	/** The monster versions that count for the task, in data order. */
	public List<Monster> monstersFor(SlayerTaskDef task)
	{
		ImmutableList.Builder<Monster> out = ImmutableList.builder();
		for (String key : task.getMonsterKeys())
		{
			out.add(monstersByKey.get(key));
		}
		return out.build();
	}

	public Optional<Monster> representative(SlayerTaskDef task)
	{
		return task.getRepresentativeKey().map(monstersByKey::get);
	}

	public Optional<KonarArea> konarArea(int areaId)
	{
		return Optional.ofNullable(konarAreas.get(areaId));
	}

	public Optional<MasterInfo> master(SlayerMaster master)
	{
		return Optional.ofNullable(masters.get(master));
	}

	/** The master for a {@code SLAYER_MASTER} varbit value. */
	public Optional<SlayerMaster> masterByGameId(int gameId)
	{
		return Optional.ofNullable(mastersByGameId.get(gameId));
	}

	/** A slayer reward referenced by the task data, by its cache gameval name. */
	public Optional<SlayerUnlockRequirement> slayerUnlock(String gameval)
	{
		return Optional.ofNullable(slayerUnlocksByGameval.get(gameval));
	}

	public Collection<SlayerUnlockRequirement> slayerUnlocks()
	{
		return slayerUnlocksByGameval.values();
	}

	/** Every RuneLite quest that some requirement in the data refers to; the profile reader reads only these. */
	public ImmutableSet<Quest> referencedQuests()
	{
		return referencedQuests;
	}

	// ---- equipment

	/** The item record with exactly this id. */
	public Optional<EquipmentItem> item(int itemId)
	{
		return Optional.ofNullable(items.get(itemId));
	}

	/**
	 * The stat-bearing record for an owned item id: the record itself, or the record a variant id maps to.
	 * Noted, placeholder and worn ids must be canonicalised by the caller first.
	 */
	public Optional<EquipmentItem> equipment(int itemId)
	{
		EquipmentItem direct = items.get(itemId);
		if (direct != null)
		{
			return Optional.of(direct);
		}
		Integer canonical = variants.get(itemId);
		return canonical == null ? Optional.empty() : Optional.of(items.get(canonical));
	}

	public Collection<EquipmentItem> items()
	{
		return items.values();
	}

	public Map<Integer, Integer> variants()
	{
		return variants;
	}

	public List<EquipmentItem> itemsInSlot(EquipmentSlot slot)
	{
		return itemsBySlot.getOrDefault(slot, ImmutableList.of());
	}

	public Optional<WeaponCategory> weaponCategory(String key)
	{
		return Optional.ofNullable(weaponCategories.get(key));
	}

	public Collection<WeaponCategory> weaponCategories()
	{
		return weaponCategories.values();
	}

	// ---- ammunition

	/**
	 * What a bow or crossbow fires; empty when the data has no rule for it (unknown) or the weapon is not a bow or
	 * crossbow.
	 */
	public Optional<AmmoRule> ammoRule(int weaponId)
	{
		return Optional.ofNullable(ammoRules.get(weaponId));
	}

	/**
	 * Curated locations of a task or boss sub-task, in data order; empty when none are curated (the generic boss
	 * task has none: the player picks a boss, and the game then reports that sub-task).
	 */
	public ImmutableList<Location> locations(TaskKey task)
	{
		return locationsByTask.getOrDefault(task, ImmutableList.of());
	}

	public Collection<Location> locations()
	{
		return locations.values();
	}

	/** Curated items and tips of a task; empty for tasks no master assigns and the generic boss task. */
	public Optional<TaskInfo> taskInfo(TaskKey task)
	{
		return Optional.ofNullable(taskInfo.get(task));
	}

	public Collection<TaskInfo> taskInfos()
	{
		return taskInfo.values();
	}

	/** A supply group by one of the {@link Supply} id constants; every constant exists (checked at load). */
	public Supply supply(String id)
	{
		Supply s = supplies.get(id);
		if (s == null)
		{
			throw new IllegalArgumentException("no supply " + id);
		}
		return s;
	}

	public Optional<TravelMethod> travelMethod(String id)
	{
		return Optional.ofNullable(travelMethods.get(id));
	}

	public Collection<TravelMethod> travelMethods()
	{
		return travelMethods.values();
	}

	/** Combination runes and rune-providing worn items. */
	public RuneSupplyData runeSupply()
	{
		return runeSupply;
	}

	public int ammoRuleCount()
	{
		return ammoRules.size();
	}

	// ---- spells

	public Optional<Spell> spell(String name)
	{
		return Optional.ofNullable(spells.get(name));
	}

	public Collection<Spell> spells()
	{
		return spells.values();
	}

	// ---- helpers

	private static void collectUnlocks(List<Requirement> requirements, Map<String, SlayerUnlockRequirement> out)
	{
		for (Requirement r : requirements)
		{
			if (r instanceof SlayerUnlockRequirement)
			{
				SlayerUnlockRequirement u = (SlayerUnlockRequirement) r;
				SlayerUnlockRequirement previous = out.putIfAbsent(u.getGameval(), u);
				if (previous != null && previous.getUnlockRow() != u.getUnlockRow())
				{
					throw new DataLoadException("tasks.json: slayer unlock " + u.getGameval() + " has rows "
						+ previous.getUnlockRow() + " and " + u.getUnlockRow());
				}
			}
			else if (r instanceof AnyOfRequirement)
			{
				collectUnlocks(((AnyOfRequirement) r).getOf(), out);
			}
		}
	}

	private void checkLocation(Location l)
	{
		String where = "locations.json " + l.getId();
		SlayerTaskDef task = tasks.get(l.getTask());
		if (task == null)
		{
			throw new DataLoadException(where + ": " + l.getTask() + " is not in tasks.json");
		}
		for (String key : l.getMonsterKeys())
		{
			if (!task.getMonsterKeys().contains(key))
			{
				throw new DataLoadException(where + ": monster \"" + key + "\" is not a monster of the task");
			}
		}
		if (l.getKonarAreaId().isPresent() && !konarAreas.containsKey(l.getKonarAreaId().getAsInt()))
		{
			throw new DataLoadException(where + ": Konar area " + l.getKonarAreaId().getAsInt() + " is not defined");
		}
		for (Location.Route r : l.getTravel())
		{
			if (!travelMethods.containsKey(r.getMethodId()))
			{
				throw new DataLoadException(where + ": travel method \"" + r.getMethodId() + "\" is not in travel.json");
			}
		}
	}

	private static void collectQuests(List<Requirement> requirements, Set<Quest> out)
	{
		for (Requirement r : requirements)
		{
			if (r instanceof QuestRequirement)
			{
				((QuestRequirement) r).getQuest().ifPresent(out::add);
			}
			else if (r instanceof AnyOfRequirement)
			{
				collectQuests(((AnyOfRequirement) r).getOf(), out);
			}
		}
	}

	private static <K, V> ImmutableMap<K, ImmutableList<V>> freeze(Map<K, List<V>> grouped)
	{
		ImmutableMap.Builder<K, ImmutableList<V>> out = ImmutableMap.builder();
		grouped.forEach((k, v) -> out.put(k, ImmutableList.copyOf(v)));
		return out.build();
	}

	private static <K, V> ImmutableMap<K, V> unique(Collection<V> values, Function<V, K> key, String file, String what)
	{
		ImmutableMap.Builder<K, V> out = ImmutableMap.builder();
		for (V v : values)
		{
			out.put(key.apply(v), v);
		}
		return buildUnique(out, file, what);
	}

	private static <K, V> ImmutableMap<K, V> buildUnique(ImmutableMap.Builder<K, V> builder, String file, String what)
	{
		try
		{
			return builder.build();
		}
		catch (IllegalArgumentException e)
		{
			throw new DataLoadException(file + ": duplicate " + what + " (" + e.getMessage() + ")", e);
		}
	}
}
