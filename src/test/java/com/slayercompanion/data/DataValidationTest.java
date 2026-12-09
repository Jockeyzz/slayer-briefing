package com.slayercompanion.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slayercompanion.data.EquipmentItem.AttackBonuses;
import com.slayercompanion.data.EquipmentItem.DefenceBonuses;
import com.slayercompanion.data.Monster.MonsterDefence;
import com.slayercompanion.data.Monster.MonsterOffence;
import com.slayercompanion.data.Monster.MonsterSkills;
import com.slayercompanion.data.SlayerTaskDef.MasterAssignment;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.QuestRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.RunesRequirement;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

/**
 * Testing layer 2: the real bundled data is complete and consistent. Parsing, required fields, enum values,
 * duplicate ids and dangling references are already enforced by {@link GameDataLoader}; loading it here proves them.
 */
public class DataValidationTest
{
	private static final TaskKey GENERIC_BOSS_TASK = TaskKey.of(TaskKey.BOSS_TASK_ID);

	private final GameData data = TestGameData.get();

	@Test
	public void itemIdsAreGamevalConstantsOrAllowListed()
	{
		Set<Integer> gameval = GamevalIds.of(ItemID.class);
		Map<Integer, String> allowed = allowList("items");
		Set<Integer> referenced = new HashSet<>();
		for (EquipmentItem item : data.items())
		{
			referenced.add(item.getId());
			forEachRequirement(item.getRequirements().orElse(ImmutableList.of()), r ->
			{
				if (r instanceof ItemRequirement)
				{
					referenced.addAll(((ItemRequirement) r).getItemIds());
				}
			});
		}
		referenced.addAll(data.variants().keySet());
		for (Spell spell : data.spells())
		{
			spell.getRunes().forEach(r -> referenced.add(r.getItemId()));
			referenced.addAll(spell.getRequiredWeaponIds());
		}
		data.runeSupply().getCombinationRunes().forEach((combo, runes) ->
		{
			referenced.add(combo);
			referenced.addAll(runes);
		});
		data.runeSupply().getItemSources().forEach((item, runes) ->
		{
			referenced.add(item);
			referenced.addAll(runes);
		});
		List<Requirement> placeRequirements = new ArrayList<>();
		data.travelMethods().forEach(m -> placeRequirements.addAll(m.getRequirements()));
		data.locations().forEach(l -> placeRequirements.addAll(l.getRequirements()));
		forEachRequirement(placeRequirements, r ->
		{
			if (r instanceof ItemRequirement)
			{
				referenced.addAll(((ItemRequirement) r).getItemIds());
			}
			else if (r instanceof RunesRequirement)
			{
				((RunesRequirement) r).getRunes().forEach(c -> referenced.add(c.getItemId()));
			}
		});
		for (TaskInfo info : data.taskInfos())
		{
			info.getItems().forEach(i ->
			{
				referenced.addAll(i.getWornItemIds());
				referenced.addAll(i.getCarriedItemIds());
			});
		}
		for (String id : Supply.ALL)
		{
			referenced.addAll(data.supply(id).getItemIds());
		}
		assertIdsKnown("item", referenced, gameval, allowed);
	}

	/** Audit: wiki text shown as-is ("max hit") carried HTML line breaks and {{plainlist}} markup. */
	@Test
	public void wikiTextShownToPlayersHasNoMarkup()
	{
		java.util.regex.Pattern markup = java.util.regex.Pattern.compile("[<>{}\\[\\]]|&[a-z]+;|UNIQ--");
		List<String> problems = new ArrayList<>();
		for (Monster m : TestGameData.get().monsters())
		{
			List<String> shown = new ArrayList<>(m.getAttackStylesRaw());
			shown.add(m.getMaxHitRaw());
			m.getPoisonRaw().ifPresent(shown::add);
			for (String text : shown)
			{
				if (text != null && markup.matcher(text).find())
				{
					problems.add(m.getKey() + ": " + text);
				}
			}
		}
		assertTrue(problems.toString(), problems.isEmpty());
	}

	@Test
	public void npcIdsAreGamevalConstantsOrAllowListed()
	{
		Set<Integer> referenced = new HashSet<>();
		data.monsters().forEach(m -> referenced.addAll(m.getNpcIds()));
		assertIdsKnown("NPC", referenced, GamevalIds.of(NpcID.class), allowList("npcs"));
	}

	@Test
	public void everyTaskHasMonstersAndARepresentativeExceptTheGenericBossTask()
	{
		List<String> problems = new ArrayList<>();
		for (SlayerTaskDef task : data.tasks())
		{
			if (task.getKey().equals(GENERIC_BOSS_TASK))
			{
				if (!task.getMonsterKeys().isEmpty() || task.getRepresentativeKey().isPresent())
				{
					problems.add(task.getKey() + ": the generic boss task should carry only master weights");
				}
				continue;
			}
			if (task.getMonsterKeys().isEmpty())
			{
				problems.add(task.getKey() + " " + task.getName() + ": no monsters");
			}
			if (!data.representative(task).isPresent())
			{
				problems.add(task.getKey() + " " + task.getName() + ": no representative");
			}
			for (Monster m : data.monstersFor(task))
			{
				if (!m.getTaskIds().contains(task.getKey().getId()))
				{
					problems.add(task.getKey() + ": member " + m.getKey() + " does not list the task id");
				}
			}
		}
		assertNoProblems(problems);
		assertTrue("generic boss task present", data.task(GENERIC_BOSS_TASK).isPresent());
	}

	@Test
	public void taskIdentityIsConsistent()
	{
		Set<Integer> regularIds = new HashSet<>();
		for (SlayerTaskDef task : data.tasks())
		{
			assertEquals(task.getKey() + " boss flag", task.getKey().getBossSublistId().isPresent(), task.isBoss());
			if (task.isBoss())
			{
				assertEquals(task.getKey() + " boss sub-tasks use id 98", TaskKey.BOSS_TASK_ID, task.getKey().getId());
				assertTrue(task.getKey() + " boss sub-tasks have no masters", task.getMasters().isEmpty());
			}
			else
			{
				regularIds.add(task.getKey().getId());
			}
		}
		// data-schema.md: 130 task ids, 1-131 except 82.
		assertEquals(130, regularIds.size());
		assertFalse(regularIds.contains(82));
	}

	@Test
	public void everyMonsterCountsForAKnownTask()
	{
		Set<Integer> taskIds = new HashSet<>();
		Set<String> members = new HashSet<>();
		for (SlayerTaskDef task : data.tasks())
		{
			taskIds.add(task.getKey().getId());
			members.addAll(task.getMonsterKeys());
		}
		List<String> problems = new ArrayList<>();
		for (Monster m : data.monsters())
		{
			if (m.getTaskIds().isEmpty() || !taskIds.containsAll(m.getTaskIds()))
			{
				problems.add(m.getKey() + ": task ids " + m.getTaskIds());
			}
			if (!members.contains(m.getKey()))
			{
				problems.add(m.getKey() + ": in no task's monster list");
			}
			if (ImmutableSet.copyOf(m.getNpcIds()).size() != m.getNpcIds().size() || m.getNpcIds().isEmpty())
			{
				problems.add(m.getKey() + ": npc ids empty or repeated " + m.getNpcIds());
			}
		}
		assertNoProblems(problems);
	}

	@Test
	public void mastersResolve()
	{
		EnumSet<SlayerMaster> defined = EnumSet.noneOf(SlayerMaster.class);
		for (SlayerMaster master : SlayerMaster.values())
		{
			data.master(master).ifPresent(m -> defined.add(m.getMaster()));
		}
		assertEquals("every SlayerMaster constant is in tasks.json", EnumSet.allOf(SlayerMaster.class), defined);
		// Core plugin constants (slayer-task-detection.md): Krystilia 7, Mortimer 10.
		assertEquals(SlayerMaster.KRYSTILIA, data.masterByGameId(7).orElse(null));
		assertEquals(SlayerMaster.MORTIMER, data.masterByGameId(10).orElse(null));
		for (SlayerMaster alias : EnumSet.of(SlayerMaster.STEVE, SlayerMaster.KURADAL))
		{
			MasterInfo info = data.master(alias).orElseThrow(AssertionError::new);
			assertFalse(alias + " has no cache id", info.getGameId().isPresent());
			assertTrue(alias + " shares a list", info.getSharesListOf().isPresent());
		}
		for (SlayerTaskDef task : data.tasks())
		{
			for (MasterAssignment a : task.getMasters())
			{
				assertTrue(task.getKey() + " weight", a.getWeight() > 0);
				if (a.getMin().isPresent())
				{
					assertTrue(task.getKey() + " amounts", a.getMin().getAsInt() <= a.getMax().orElse(-1));
				}
				if (a.getMaster() != SlayerMaster.KONAR)
				{
					assertTrue(task.getKey() + " only Konar has areas", a.getKonarAreaIds().isEmpty());
				}
			}
		}
	}

	@Test
	public void monsterStatsAreWithinSaneRanges()
	{
		List<String> problems = new ArrayList<>();
		for (Monster m : data.monsters())
		{
			String k = m.getKey();
			MonsterSkills s = m.getSkills();
			range(problems, k, "hitpoints", s.getHitpoints(), 1, 5000);
			for (int v : new int[]{s.getAttack(), s.getStrength(), s.getDefence(), s.getMagic(), s.getRanged()})
			{
				range(problems, k, "skill", v, 0, 2000);
			}
			MonsterOffence o = m.getOffence();
			for (int v : new int[]{o.getAttack(), o.getStrength(), o.getRanged(), o.getRangedStrength(), o.getMagic(),
				o.getMagicStrength()})
			{
				range(problems, k, "offence", v, -100, 1000);
			}
			MonsterDefence d = m.getDefence();
			for (int v : new int[]{d.getStab(), d.getSlash(), d.getCrush(), d.getMagic(), d.getRangedLight(),
				d.getRangedStandard(), d.getRangedHeavy()})
			{
				range(problems, k, "defence", v, -200, 2500);
			}
			range(problems, k, "flatArmour", d.getFlatArmour(), -50, 50);
			range(problems, k, "combatLevel", m.getCombatLevel(), 0, 2000);
			range(problems, k, "size", m.getSize(), 0, 10);
			range(problems, k, "attackSpeed", m.getAttackSpeed(), -1, 20);
			m.getWeakness().ifPresent(w -> range(problems, k, "weakness", w.getPercent(), 0, 200));
			m.getSlayerLevel().ifPresent(l -> range(problems, k, "slayerLevel", l, 1, 99));
			if (m.getAttackStyles().size() > m.getAttackStylesRaw().size())
			{
				problems.add(k + ": more normalised attack styles than raw ones");
			}
		}
		assertNoProblems(problems);
	}

	@Test
	public void equipmentBonusesAreWithinSaneRanges()
	{
		List<String> problems = new ArrayList<>();
		for (EquipmentItem i : data.items())
		{
			String k = i.getId() + " " + i.getName();
			AttackBonuses a = i.getOffence();
			for (int v : new int[]{a.getStab(), a.getSlash(), a.getCrush(), a.getMagic(), a.getRanged()})
			{
				range(problems, k, "attack bonus", v, -100, 250);
			}
			DefenceBonuses d = i.getDefence();
			for (int v : new int[]{d.getStab(), d.getSlash(), d.getCrush(), d.getMagic(), d.getRanged()})
			{
				range(problems, k, "defence bonus", v, -100, 250);
			}
			range(problems, k, "strength", i.getBonuses().getStrength(), -100, 200);
			range(problems, k, "ranged strength", i.getBonuses().getRangedStrength(), 0, 200);
			range(problems, k, "prayer", i.getBonuses().getPrayer(), -10, 100);
			double magicDamage = i.getBonuses().getMagicDamage();
			if (magicDamage < -100 || magicDamage > 100)
			{
				problems.add(k + ": magic damage " + magicDamage);
			}
			range(problems, k, "speed", i.getSpeed(), -1, 10);
			// The calc data gives a few shield-slot items a weapon category (trophies, Demonic sceptre), so only
			// the two-handed flag is checked here.
			if (i.getSlot() != EquipmentSlot.WEAPON && i.isTwoHanded())
			{
				problems.add(k + ": non-weapon marked two-handed");
			}
			if (i.getRequirements().isKnown() == i.getRequirementCandidates().isPresent())
			{
				problems.add(k + ": candidates must be given exactly when requirements are unknown");
			}
		}
		assertNoProblems(problems);
	}

	@Test
	public void everyEffectIsUsedAndEveryCategoryHasStyles()
	{
		EnumSet<Effect> used = EnumSet.noneOf(Effect.class);
		data.items().forEach(i -> used.addAll(i.getEffects()));
		assertEquals("every effect id in dps-formulas.md section 10 is on some item", EnumSet.allOf(Effect.class), used);
		for (WeaponCategory c : data.weaponCategories())
		{
			assertFalse(c.getKey() + " has styles", c.getStyles().isEmpty());
		}
	}

	@Test
	public void everyQuestRequirementResolvesToARuneLiteQuest()
	{
		List<Requirement> all = new ArrayList<>();
		data.items().forEach(i -> all.addAll(i.getRequirements().orElse(ImmutableList.of())));
		data.spells().forEach(s -> all.addAll(s.getRequirements()));
		data.tasks().forEach(t -> all.addAll(t.getOtherRequirements()));
		data.locations().forEach(l -> all.addAll(l.getRequirements()));
		data.travelMethods().forEach(m -> all.addAll(m.getRequirements()));
		List<String> problems = new ArrayList<>();
		forEachRequirement(all, r ->
		{
			if (r instanceof QuestRequirement && !((QuestRequirement) r).getQuest().isPresent())
			{
				problems.add("quest not in RuneLite's Quest enum: " + ((QuestRequirement) r).getQuestName());
			}
		});
		assertNoProblems(problems);
	}

	/**
	 * Map points (Shortest Path targets): real-looking game tiles with a source, and coverage that does not
	 * silently drop (144 of 149 tasks with a point; 139, after datagen kept only pins in game
	 * coordinates that Shortest Path can lead to, falling back to entrances).
	 */
	@Test
	public void locationMapPointsArePlausibleAndCovered()
	{
		List<String> problems = new ArrayList<>();
		Set<TaskKey> tasksWithPoints = new HashSet<>();
		Set<TaskKey> tasks = new HashSet<>();
		int monsters = 0;
		for (Location l : data.locations())
		{
			tasks.add(l.getTask());
			for (Location.MapPoint p : l.getPoints())
			{
				// Game tiles sit roughly within x 1000-4200, y 1000-13000 (Cerberus's lair is near y 1250, dungeons
				// above y 9000); planes 0-3. Catches swapped or truncated coordinates.
				if (p.getX() < 1000 || p.getX() > 4200 || p.getY() < 1000 || p.getY() > 13000 || p.getPlane() < 0
					|| p.getPlane() > 3)
				{
					problems.add(l.getId() + ": implausible point " + p);
				}
			}
			if (!l.getPoints().isEmpty())
			{
				tasksWithPoints.add(l.getTask());
				if (!l.getPointsSource().get().startsWith("https://oldschool.runescape.wiki/w/"))
				{
					problems.add(l.getId() + ": points source " + l.getPointsSource().get());
				}
			}
			if (l.getPointsFrom() == Location.PointsFrom.MONSTERS)
			{
				monsters++;
				if (!l.getPointsSource().get().equals(l.getSource()))
				{
					problems.add(l.getId() + ": monster pins come from the location's own table");
				}
			}
		}
		assertNoProblems(problems);
		assertTrue("locations with monster pins: " + monsters, monsters >= 300);
		assertTrue("tasks with a point: " + tasksWithPoints.size() + " of " + tasks.size(),
			tasksWithPoints.size() >= 139);
	}

	/**
	 * In-client reports ("Destination could not be reached", Kalphite Cave path to the wrong spot): spots datagen
	 * corrected against Shortest Path's map, pinned so a regeneration cannot quietly bring the bad ones back.
	 */
	@Test
	public void shortestPathSpotsKnownFromTheClientTest()
	{
		Map<String, Location> byId = new HashMap<>();
		data.locations().forEach(l -> byId.put(l.getId(), l));
		// Wiki tables leave the floor at 0; the game has the basement on plane 3 and God Wars on plane 2.
		assertTrue(byId.get("abyssal-demons/slayer-tower-basement").getPoints().stream().allMatch(p -> p.getPlane() == 3));
		assertTrue(byId.get("aviansies/god-wars-dungeon").getPoints().stream().allMatch(p -> p.getPlane() == 2));
		// Wiki pins in another map layout: the path goes to the entrance instead.
		Location cave = byId.get("kalphites/kalphite-cave");
		assertEquals(Location.PointsFrom.ENTRANCE, cave.getPointsFrom());
		assertEquals(List.of(new Location.MapPoint(1311, 3807, 0)), byId.get("hydras/karuulm-slayer-dungeon")
			.getPoints());
		assertEquals(List.of(new Location.MapPoint(3227, 3108, 0)), byId.get("kalphites/kalphite-lair").getPoints());
	}

	@Test
	public void locationsAndTravelAreConsistent()
	{
		List<String> problems = new ArrayList<>();
		Set<String> usedMethods = new HashSet<>();
		for (Location l : data.locations())
		{
			if (l.getMonsterKeys().isEmpty())
			{
				problems.add(l.getId() + ": no monsters");
			}
			if (!l.getTravel().isEmpty() && !l.getRoutesSource().isPresent())
			{
				problems.add(l.getId() + ": routes without a routesSource");
			}
			l.getRoutesSource().ifPresent(src -> source(problems, l.getId() + " routes", src));
			if (l.getGoodForBursting() == TriState.YES && l.getMultiCombat() == TriState.NO)
			{
				problems.add(l.getId() + ": good for bursting in a single-combat area");
			}
			for (Location.Route r : l.getTravel())
			{
				usedMethods.add(r.getMethodId());
				if (r.isWalkComplete() && !r.isSurfaceComplete())
				{
					problems.add(l.getId() + " " + r.getMethodId() + ": complete walk with an incomplete surface");
				}
				if (r.getWalkSeconds() < 0 || r.getWalkTiles() < 0 || r.getTransitions() < 0)
				{
					problems.add(l.getId() + " " + r.getMethodId() + ": negative estimate");
				}
				// Running: 2 tiles per 0.6 s tick; transitions 2 ticks each (estimate rule in locations.json).
				double expected = r.getWalkTiles() * 0.3 + r.getTransitions() * 1.2;
				if (Math.abs(expected - r.getWalkSeconds()) > 0.051)
				{
					problems.add(l.getId() + " " + r.getMethodId() + ": walkSeconds " + r.getWalkSeconds()
						+ " does not follow the estimate rule (" + expected + ")");
				}
			}
		}
		for (TravelMethod m : data.travelMethods())
		{
			if (!usedMethods.contains(m.getId()))
			{
				problems.add("travel method " + m.getId() + " is not used by any location");
			}
			if ((m.getKind() == TravelMethod.Kind.WALK) != (m.getCastSeconds() == 0) || m.getCastSeconds() < 0)
			{
				problems.add("travel method " + m.getId() + ": castSeconds must be positive (0 only for WALK)");
			}
		}
		// Coverage (every task a player can hold has a location maxed-main can reach) is LocationCoverageTest.
		assertNoProblems(problems);
	}

	/**
	 * Every task a player can hold has curated task info (an entry with no items is a statement: the wiki lists
	 * no required items), every item need names something to own or is a weapon rule, and worn options are
	 * equipment records the optimiser can put in a loadout.
	 */
	@Test
	public void everyHoldableTaskHasTaskInfo()
	{
		List<String> problems = new ArrayList<>();
		for (SlayerTaskDef t : data.tasks())
		{
			boolean holdable = !t.getMonsterKeys().isEmpty() && (!t.getMasters().isEmpty() || t.isBoss());
			if (holdable && !data.taskInfo(t.getKey()).isPresent())
			{
				problems.add(t.getKey() + " " + t.getName() + ": no task info");
			}
		}
		for (TaskInfo info : data.taskInfos())
		{
			Set<String> ids = new HashSet<>();
			for (TaskItem i : info.getItems())
			{
				String where = info.getTask() + " " + i.getId();
				if (!ids.add(i.getId()))
				{
					problems.add(where + ": duplicate id");
				}
				if (i.getRole() != TaskItem.Role.WEAPON && i.getWornItemIds().isEmpty() && i.getCarriedItemIds().isEmpty())
				{
					problems.add(where + ": nothing to own");
				}
				i.getWornItemIds().forEach(id ->
				{
					if (!data.item(id).isPresent())
					{
						problems.add(where + ": worn " + id + " is not an equipment record");
					}
				});
			}
		}
		assertTrue("task info covers " + data.taskInfos().size() + " tasks", data.taskInfos().size() >= 149);
		assertNoProblems(problems);
	}

	@Test
	public void everyRecordHasASource()
	{
		List<String> problems = new ArrayList<>();
		data.locations().forEach(l -> source(problems, l.getId(), l.getSource()));
		data.travelMethods().forEach(m -> source(problems, "travel " + m.getId(), m.getSource()));
		data.monsters().forEach(m -> source(problems, m.getKey(), m.getSource()));
		data.tasks().forEach(t -> source(problems, t.getKey().toString(), t.getSource()));
		for (TaskInfo info : data.taskInfos())
		{
			source(problems, "task info " + info.getTask(), info.getSource());
			info.getItems().forEach(i -> source(problems, "task info " + info.getTask() + " " + i.getId(), i.getSource()));
			info.getNotes().forEach(n -> source(problems, "task info " + info.getTask() + " note", n.getSource()));
		}
		Supply.ALL.forEach(id -> source(problems, "supply " + id, data.supply(id).getSource()));
		data.items().forEach(i -> source(problems, "item " + i.getId(), i.getSource()));
		data.spells().forEach(s ->
		{
			if (s.getSources().isEmpty())
			{
				problems.add(s.getName() + ": no sources");
			}
			s.getSources().forEach(src -> source(problems, s.getName(), src));
		});
		for (SlayerTaskDef t : data.tasks())
		{
			for (MasterAssignment a : t.getMasters())
			{
				a.getKonarAreaIds().forEach(id -> data.konarArea(id)
					.ifPresent(area -> source(problems, "area " + id, area.getSource())));
			}
		}
		assertNoProblems(problems);
	}

	@Test
	public void spellsReferenceOwnedThings()
	{
		for (Spell s : data.spells())
		{
			assertTrue(s.getName() + " has a max hit", s.getBaseMaxHit().isPresent() || s.getMaxHitFormula().isPresent());
			for (int weaponId : s.getRequiredWeaponIds())
			{
				assertTrue(s.getName() + " weapon " + weaponId, data.equipment(weaponId).isPresent());
			}
			for (Spell.RuneCost rune : s.getRunes())
			{
				assertTrue(s.getName() + " rune qty", rune.getQuantity() > 0);
			}
		}
	}

	@Test
	public void allowListEntriesHaveReasons()
	{
		JsonObject root = readAllowList();
		for (String kind : new String[]{"items", "npcs"})
		{
			for (JsonElement e : root.getAsJsonArray(kind))
			{
				JsonObject o = e.getAsJsonObject();
				assertTrue("allow-list entry needs an id", o.has("id"));
				assertTrue("allow-list entry " + o.get("id") + " needs a reason",
					o.has("reason") && !o.get("reason").getAsString().trim().isEmpty());
			}
		}
	}

	// ---- helpers

	private static void forEachRequirement(List<Requirement> requirements, Consumer<Requirement> action)
	{
		for (Requirement r : requirements)
		{
			action.accept(r);
			if (r instanceof AnyOfRequirement)
			{
				forEachRequirement(((AnyOfRequirement) r).getOf(), action);
			}
		}
	}

	private static void assertIdsKnown(String what, Set<Integer> referenced, Set<Integer> gameval,
		Map<Integer, String> allowed)
	{
		List<String> problems = new ArrayList<>();
		for (int id : referenced)
		{
			if (!gameval.contains(id) && !allowed.containsKey(id))
			{
				problems.add(what + " id " + id + " is neither a gameval constant nor allow-listed");
			}
		}
		for (int id : allowed.keySet())
		{
			if (gameval.contains(id) || !referenced.contains(id))
			{
				problems.add(what + " allow-list entry " + id + " is no longer needed");
			}
		}
		assertNoProblems(problems);
	}

	private static Map<Integer, String> allowList(String kind)
	{
		Map<Integer, String> out = new HashMap<>();
		JsonArray entries = readAllowList().getAsJsonArray(kind);
		for (JsonElement e : entries)
		{
			JsonObject o = e.getAsJsonObject();
			out.put(o.get("id").getAsInt(), o.get("reason").getAsString());
		}
		return out;
	}

	private static JsonObject readAllowList()
	{
		try (Reader r = new InputStreamReader(DataValidationTest.class.getResourceAsStream(
			"/validation/id-allowlist.json"), StandardCharsets.UTF_8))
		{
			return TestGameData.gson().fromJson(r, JsonObject.class);
		}
		catch (IOException e)
		{
			throw new AssertionError(e);
		}
	}

	private static void source(List<String> problems, String record, String source)
	{
		if (source == null || !(source.startsWith("https://oldschool.runescape.wiki/") || source.startsWith("cache:")
			|| source.startsWith("calc:")))
		{
			problems.add(record + ": source \"" + source + "\" is not a wiki URL, cache or calc reference");
		}
	}

	private static void range(List<String> problems, String record, String field, int value, int min, int max)
	{
		if (value < min || value > max)
		{
			problems.add(record + ": " + field + " " + value + " outside [" + min + ", " + max + "]");
		}
	}

	private static void assertNoProblems(List<String> problems)
	{
		assertTrue(problems.size() + " problem(s):\n" + String.join("\n", problems.subList(0,
			Math.min(problems.size(), 50))), problems.isEmpty());
	}
}
