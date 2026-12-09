package com.slayercompanion.data;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.slayercompanion.data.EquipmentItem.AttackBonuses;
import com.slayercompanion.data.EquipmentItem.DefenceBonuses;
import com.slayercompanion.data.EquipmentItem.OtherBonuses;
import com.slayercompanion.data.EquipmentItem.RequirementCandidates;
import com.slayercompanion.data.JsonDto.CategoryDto;
import com.slayercompanion.data.JsonDto.ItemDto;
import com.slayercompanion.data.JsonDto.KonarAreaDto;
import com.slayercompanion.data.JsonDto.MasterAssignmentDto;
import com.slayercompanion.data.JsonDto.MasterDto;
import com.slayercompanion.data.JsonDto.ModifierDto;
import com.slayercompanion.data.JsonDto.MonsterDto;
import com.slayercompanion.data.JsonDto.RequirementDto;
import com.slayercompanion.data.JsonDto.RuneDto;
import com.slayercompanion.data.JsonDto.SpellDto;
import com.slayercompanion.data.JsonDto.StyleDto;
import com.slayercompanion.data.JsonDto.TaskDto;
import com.slayercompanion.data.Monster.MonsterDefence;
import com.slayercompanion.data.Monster.MonsterOffence;
import com.slayercompanion.data.Monster.MonsterSkills;
import com.slayercompanion.data.Monster.Weakness;
import com.slayercompanion.data.SlayerTaskDef.MasterAssignment;
import com.slayercompanion.data.SlayerTaskDef.TaskExtension;
import com.slayercompanion.data.SlayerTaskDef.TaskModifier;
import com.slayercompanion.data.Spell.RuneCost;
import com.slayercompanion.data.requirement.AnyOfRequirement;
import com.slayercompanion.data.requirement.Assumption;
import com.slayercompanion.data.requirement.AssumptionRequirement;
import com.slayercompanion.data.requirement.CombatLevelRequirement;
import com.slayercompanion.data.requirement.DiaryRequirement;
import com.slayercompanion.data.requirement.ItemRequirement;
import com.slayercompanion.data.requirement.MembersRequirement;
import com.slayercompanion.data.requirement.QuestRequirement;
import com.slayercompanion.data.requirement.Requirement;
import com.slayercompanion.data.requirement.RequirementType;
import com.slayercompanion.data.requirement.RunesRequirement;
import com.slayercompanion.data.requirement.SkillRequirement;
import com.slayercompanion.data.requirement.SlayerUnlockRequirement;
import com.slayercompanion.data.requirement.SpellbookRequirement;
import com.slayercompanion.data.requirement.UnknownRequirement;
import com.slayercompanion.data.requirement.VarbitRequirement;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Function;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

/**
 * Turns the raw JSON shapes into immutable models. Every missing field or unknown enum value fails with a
 * {@link DataLoadException} naming the file, the record and the field, so a broken data file is caught at load.
 */
final class DataConverter
{
	private static final String UNKNOWN = "unknown";

	private final Gson gson;
	private final Map<String, Quest> questsByName = new HashMap<>();

	DataConverter(Gson gson)
	{
		this.gson = gson;
		for (Quest quest : Quest.values())
		{
			questsByName.putIfAbsent(quest.getName(), quest);
		}
	}

	// ---- monsters.json

	Monster monster(MonsterDto m, String where)
	{
		Map<String, Integer> sk = req(m.skills, where, "skills");
		Map<String, Integer> off = req(m.offensive, where, "offensive");
		Map<String, Integer> def = req(m.defensive, where, "defensive");
		return new Monster(
			req(m.key, where, "key"),
			req(m.name, where, "name"),
			Optional.ofNullable(m.version),
			ints(m.npcIds, where, "npcIds"),
			req(m.combatLevel, where, "combatLevel"),
			req(m.size, where, "size"),
			req(m.attackSpeed, where, "attackSpeed"),
			new MonsterSkills(
				key(sk, "hp", where, "skills"), key(sk, "atk", where, "skills"), key(sk, "str", where, "skills"),
				key(sk, "def", where, "skills"), key(sk, "magic", where, "skills"), key(sk, "ranged", where, "skills")),
			new MonsterOffence(
				key(off, "atk", where, "offensive"), key(off, "str", where, "offensive"),
				key(off, "ranged", where, "offensive"), key(off, "rangedStr", where, "offensive"),
				key(off, "magic", where, "offensive"), key(off, "magicStr", where, "offensive")),
			new MonsterDefence(
				key(def, "stab", where, "defensive"), key(def, "slash", where, "defensive"),
				key(def, "crush", where, "defensive"), key(def, "magic", where, "defensive"),
				key(def, "light", where, "defensive"), key(def, "standard", where, "defensive"),
				key(def, "heavy", where, "defensive"), key(def, "flatArmour", where, "defensive")),
			ImmutableSet.copyOf(enums(MonsterAttribute.class, m.attributes, true, where, "attributes")),
			m.weakness == null ? Optional.empty() : Optional.of(new Weakness(
				enumValue(Element.class, m.weakness.element, false, where, "weakness.element"),
				req(m.weakness.percent, where, "weakness.percent"))),
			enums(AttackStyle.class, m.attackStyles, false, where, "attackStyles"),
			strings(m.attackStylesRaw, where, "attackStylesRaw"),
			req(m.maxHit, where, "maxHit"),
			enumValue(Poison.class, m.poison, false, where, "poison"),
			Optional.ofNullable(m.poisonRaw),
			m.slayerLevel == null ? OptionalInt.empty() : OptionalInt.of(m.slayerLevel),
			m.slayerXp == null ? OptionalDouble.empty() : OptionalDouble.of(m.slayerXp),
			enumValue(TriState.class, m.cannonImmune, true, where, "cannonImmune"),
			m.burnImmunity == null ? Optional.empty()
				: Optional.of(enumValue(BurnImmunity.class, m.burnImmunity, false, where, "burnImmunity")),
			ints(m.taskIds, where, "taskIds"),
			req(m.source, where, "source"));
	}

	// ---- tasks.json

	SlayerTaskDef task(TaskDto t, String where)
	{
		int id = req(t.id, where, "id");
		TaskKey key = t.bossSublistId == null ? TaskKey.of(id) : TaskKey.boss(id, t.bossSublistId);
		ImmutableList.Builder<MasterAssignment> masters = ImmutableList.builder();
		List<MasterAssignmentDto> masterDtos = req(t.masters, where, "masters");
		for (int i = 0; i < masterDtos.size(); i++)
		{
			masters.add(assignment(req(masterDtos.get(i), where, "masters[" + i + "]"), where + " masters[" + i + "]"));
		}
		return new SlayerTaskDef(
			key,
			req(t.name, where, "name"),
			req(t.isBoss, where, "isBoss"),
			req(t.slayerLevel, where, "slayerLevel"),
			req(t.combatLevel, where, "combatLevel"),
			requirements(t.otherRequirements, where, "otherRequirements"),
			t.extension == null ? Optional.empty() : Optional.of(new TaskExtension(
				requirement(req(t.extension.unlock, where, "extension.unlock"), where + " extension.unlock"),
				req(t.extension.min, where, "extension.min"),
				req(t.extension.max, where, "extension.max"),
				req(t.extension.additive, where, "extension.additive"))),
			masters.build(),
			strings(t.monsterKeys, where, "monsterKeys"),
			Optional.ofNullable(t.representative),
			req(t.source, where, "source"));
	}

	private MasterAssignment assignment(MasterAssignmentDto a, String where)
	{
		ImmutableList.Builder<TaskModifier> modifiers = ImmutableList.builder();
		for (ModifierDto m : req(a.modifiers, where, "modifiers"))
		{
			req(m, where, "modifiers[]");
			modifiers.add(new TaskModifier(req(m.modifier, where, "modifiers[].modifier"),
				req(m.min, where, "modifiers[].min"), req(m.max, where, "modifiers[].max")));
		}
		return new MasterAssignment(
			enumValue(SlayerMaster.class, a.master, false, where, "master"),
			req(a.weight, where, "weight"),
			a.min == null ? OptionalInt.empty() : OptionalInt.of(a.min),
			a.max == null ? OptionalInt.empty() : OptionalInt.of(a.max),
			a.unlock == null ? Optional.empty() : Optional.of(requirement(a.unlock, where + " unlock")),
			ints(a.konarAreaIds, where, "konarAreaIds"),
			modifiers.build());
	}

	KonarArea konarArea(KonarAreaDto a, String where)
	{
		return new KonarArea(
			req(a.id, where, "id"),
			req(a.name, where, "name"),
			req(a.text, where, "text"),
			requirements(a.requirements, where, "requirements"),
			req(a.source, where, "source"));
	}

	MasterInfo master(MasterDto m, String where)
	{
		return new MasterInfo(
			enumValue(SlayerMaster.class, m.name, false, where, "name"),
			m.id == null ? OptionalInt.empty() : OptionalInt.of(m.id),
			req(m.display, where, "display"),
			m.sharesListOf == null ? Optional.empty()
				: Optional.of(enumValue(SlayerMaster.class, m.sharesListOf, false, where, "sharesListOf")),
			req(m.source, where, "source"));
	}

	// ---- equipment.json

	EquipmentItem item(ItemDto i, String where)
	{
		Map<String, Integer> off = req(i.offensive, where, "offensive");
		Map<String, Integer> def = req(i.defensive, where, "defensive");
		JsonDto.BonusesDto b = req(i.bonuses, where, "bonuses");
		String version = req(i.version, where, "version");
		return new EquipmentItem(
			req(i.id, where, "id"),
			req(i.name, where, "name"),
			version.isEmpty() ? Optional.empty() : Optional.of(version),
			enumValue(EquipmentSlot.class, i.slot, false, where, "slot"),
			new AttackBonuses(
				key(off, "stab", where, "offensive"), key(off, "slash", where, "offensive"),
				key(off, "crush", where, "offensive"), key(off, "magic", where, "offensive"),
				key(off, "ranged", where, "offensive")),
			new DefenceBonuses(
				key(def, "stab", where, "defensive"), key(def, "slash", where, "defensive"),
				key(def, "crush", where, "defensive"), key(def, "magic", where, "defensive"),
				key(def, "ranged", where, "defensive")),
			new OtherBonuses(
				req(b.str, where, "bonuses.str"), req(b.rangedStr, where, "bonuses.rangedStr"),
				req(b.magicDmg, where, "bonuses.magicDmg"), req(b.prayer, where, "bonuses.prayer")),
			req(i.speed, where, "speed"),
			Optional.ofNullable(i.weaponCategory),
			req(i.twoHanded, where, "twoHanded"),
			itemRequirements(i.requirements, where),
			req(i.requirementsSource, where, "requirementsSource"),
			i.requirementCandidates == null ? Optional.empty() : Optional.of(new RequirementCandidates(
				requirements(i.requirementCandidates.cache, where, "requirementCandidates.cache"),
				requirements(i.requirementCandidates.wiki, where, "requirementCandidates.wiki"))),
			ImmutableSet.copyOf(enums(Effect.class, i.effects, false, where, "effects")),
			req(i.canonicalId, where, "canonicalId"),
			req(i.source, where, "source"));
	}

	private Known<ImmutableList<Requirement>> itemRequirements(JsonElement json, String where)
	{
		req(json, where, "requirements");
		if (json.isJsonPrimitive() && UNKNOWN.equals(json.getAsString()))
		{
			return Known.unknown();
		}
		if (!json.isJsonArray())
		{
			throw new DataLoadException(where + ": requirements must be a list or \"unknown\", got " + json);
		}
		ImmutableList.Builder<Requirement> out = ImmutableList.builder();
		for (int n = 0; n < json.getAsJsonArray().size(); n++)
		{
			JsonElement e = json.getAsJsonArray().get(n);
			if (!e.isJsonObject())
			{
				throw new DataLoadException(where + ": requirements[" + n + "] must be an object, got " + e);
			}
			out.add(requirement(gson.fromJson(e, RequirementDto.class), where + " requirements[" + n + "]"));
		}
		return Known.of(out.build());
	}

	// ---- weapon-styles.json

	WeaponCategory weaponCategory(String key, CategoryDto c, String where)
	{
		ImmutableList.Builder<WeaponStyle> styles = ImmutableList.builder();
		List<StyleDto> dtos = req(c.styles, where, "styles");
		for (int n = 0; n < dtos.size(); n++)
		{
			styles.add(style(req(dtos.get(n), where, "styles[" + n + "]"), where + " styles[" + n + "]"));
		}
		return new WeaponCategory(key, req(c.name, where, "name"),
			enumValue(CategoryCombat.class, c.combat, false, where, "combat"), styles.build());
	}

	private WeaponStyle style(StyleDto s, String where)
	{
		ImmutableMap.Builder<Skill, Integer> boost = ImmutableMap.builder();
		for (Map.Entry<String, Integer> e : req(s.boost, where, "boost").entrySet())
		{
			boost.put(enumValue(Skill.class, e.getKey(), false, where, "boost"), req(e.getValue(), where, "boost value"));
		}
		return new WeaponStyle(
			req(s.name, where, "name"),
			enumValue(AttackType.class, s.attackType, false, where, "attackType"),
			s.rangedType == null ? Optional.empty()
				: Optional.of(enumValue(RangedType.class, s.rangedType, false, where, "rangedType")),
			enumValue(Stance.class, s.stance, false, where, "stance"),
			enums(Skill.class, s.experience, false, where, "experience"),
			boost.build(),
			req(s.boostRaw, where, "boostRaw"),
			Optional.ofNullable(s.description));
	}

	// ---- ammo.json

	AmmoRule ammoRule(JsonDto.AmmoWeaponDto a, String where)
	{
		boolean fires = req(a.firesAmmo, where, "firesAmmo");
		ImmutableSet<Integer> ids = ImmutableSet.copyOf(req(a.ammoIds, where, "ammoIds"));
		if (!fires && !ids.isEmpty())
		{
			throw new DataLoadException(where + ": fires no ammunition but lists ammoIds");
		}
		return new AmmoRule(req(a.id, where, "id"), fires, ids, req(a.rule, where, "rule"),
			req(a.source, where, "source"));
	}

	// ---- locations.json / travel.json

	TravelMethod travelMethod(JsonDto.TravelMethodDto m, String where)
	{
		Optional<TravelMethod.Tile> arrival = Optional.empty();
		if (m.arrival != null)
		{
			arrival = Optional.of(new TravelMethod.Tile(req(m.arrival.x, where, "arrival.x"),
				req(m.arrival.y, where, "arrival.y"), req(m.arrival.plane, where, "arrival.plane")));
		}
		return new TravelMethod(req(m.id, where, "id"), req(m.name, where, "name"),
			enumValue(TravelMethod.Kind.class, m.kind, false, where, "kind"), req(m.destination, where, "destination"),
			arrival, req(m.castSeconds, where, "castSeconds"), requirements(m.requirements, where, "requirements"),
			req(m.source, where, "source"));
	}

	Location location(JsonDto.LocationDto l, String where)
	{
		ImmutableList.Builder<Location.Route> routes = ImmutableList.builder();
		List<JsonDto.RouteDto> travel = req(l.travel, where, "travel");
		for (int n = 0; n < travel.size(); n++)
		{
			String rw = where + " travel[" + n + "]";
			JsonDto.RouteDto r = req(travel.get(n), rw, "route");
			routes.add(new Location.Route(req(r.methodId, rw, "methodId"), req(r.walkSeconds, rw, "walkSeconds"),
				req(r.walkTiles, rw, "walkTiles"), req(r.transitions, rw, "transitions"),
				req(r.walkComplete, rw, "walkComplete"), req(r.surfaceComplete, rw, "surfaceComplete")));
		}
		ImmutableList.Builder<Location.MapPoint> points = ImmutableList.builder();
		List<JsonDto.TileDto> rawPoints = req(l.points, where, "points");
		for (int n = 0; n < rawPoints.size(); n++)
		{
			String pw = where + " points[" + n + "]";
			JsonDto.TileDto t = req(rawPoints.get(n), pw, "point");
			points.add(new Location.MapPoint(req(t.x, pw, "x"), req(t.y, pw, "y"), req(t.plane, pw, "plane")));
		}
		Location.PointsFrom from = l.pointsFrom == null ? Location.PointsFrom.NONE
			: enumValue(Location.PointsFrom.class, l.pointsFrom, true, where, "pointsFrom");
		if ((from == Location.PointsFrom.NONE) != rawPoints.isEmpty() || (l.pointsSource == null) != rawPoints.isEmpty())
		{
			throw new DataLoadException(where + ": \"points\", \"pointsFrom\" and \"pointsSource\" must be all set or all "
				+ "empty");
		}
		TaskKey task = l.bossSublistId == null ? TaskKey.of(req(l.taskId, where, "taskId"))
			: TaskKey.boss(req(l.taskId, where, "taskId"), l.bossSublistId);
		return new Location(req(l.id, where, "id"), task, req(l.name, where, "name"),
			l.konarAreaId == null ? OptionalInt.empty() : OptionalInt.of(l.konarAreaId),
			ImmutableList.copyOf(req(l.monsterKeys, where, "monsterKeys")),
			l.spawnCount == null ? OptionalInt.empty() : OptionalInt.of(l.spawnCount),
			enumValue(TriState.class, l.multiCombat, true, where, "multiCombat"),
			enumValue(TriState.class, l.cannon, true, where, "cannon"),
			enumValue(TriState.class, l.safespot, true, where, "safespot"),
			enumValue(TriState.class, l.goodForBursting, true, where, "goodForBursting"),
			req(l.wilderness, where, "wilderness"), req(l.taskOnly, where, "taskOnly"),
			requirements(l.requirements, where, "requirements"), routes.build(), req(l.source, where, "source"),
			Optional.ofNullable(l.routesSource), points.build(), from, Optional.ofNullable(l.pointsSource));
	}

	// ---- task-info.json (item ids are canonicalised later by GameData, which knows the equipment variants)

	Supply supply(JsonDto.SupplyDto s, String where)
	{
		return new Supply(req(s.id, where, "id"), req(s.label, where, "label"), req(s.reason, where, "reason"),
			ints(s.itemIds, where, "itemIds"), requirements(s.requirements, where, "requirements"),
			req(s.source, where, "source"));
	}

	TaskInfo taskInfo(JsonDto.TaskInfoDto t, String where)
	{
		TaskKey task = t.bossSublistId == null ? TaskKey.of(req(t.taskId, where, "taskId"))
			: TaskKey.boss(req(t.taskId, where, "taskId"), t.bossSublistId);
		ImmutableList.Builder<TaskItem> items = ImmutableList.builder();
		List<JsonDto.TaskItemDto> itemDtos = req(t.items, where, "items");
		for (int n = 0; n < itemDtos.size(); n++)
		{
			JsonDto.TaskItemDto i = req(itemDtos.get(n), where, "items[" + n + "]");
			String iw = where + " items[" + n + "] (" + i.id + ")";
			Optional<SlayerUnlockRequirement> unlock = Optional.empty();
			if (i.autoUnlock != null)
			{
				Requirement r = requirement(i.autoUnlock, iw + " autoUnlock");
				if (!(r instanceof SlayerUnlockRequirement))
				{
					throw new DataLoadException(iw + ": autoUnlock must be a slayerUnlock requirement");
				}
				unlock = Optional.of((SlayerUnlockRequirement) r);
			}
			items.add(new TaskItem(req(i.id, iw, "id"), enumValue(TaskItem.Role.class, i.role, false, iw, "role"),
				req(i.label, iw, "label"), req(i.reason, iw, "reason"), ints(i.wornItemIds, iw, "wornItemIds"),
				ints(i.carriedItemIds, iw, "carriedItemIds"), Optional.ofNullable(i.quantity),
				ImmutableSet.copyOf(strings(i.monsterKeys, iw, "monsterKeys")),
				i.exemptBy == null ? Optional.empty() : Optional.of(requirement(i.exemptBy, iw + " exemptBy")),
				unlock, req(i.source, iw, "source")));
		}
		ImmutableList.Builder<TaskInfo.Note> notes = ImmutableList.builder();
		for (JsonDto.NoteDto n : req(t.notes, where, "notes"))
		{
			req(n, where, "notes[]");
			notes.add(new TaskInfo.Note(req(n.text, where, "notes[].text"), req(n.source, where, "notes[].source")));
		}
		return new TaskInfo(task, req(t.name, where, "name"), items.build(), notes.build(),
			req(t.source, where, "source"));
	}

	// ---- spells.json

	Spell spell(SpellDto s, String where)
	{
		ImmutableList.Builder<RuneCost> runes = ImmutableList.builder();
		for (RuneDto r : req(s.runes, where, "runes"))
		{
			req(r, where, "runes[]");
			runes.add(new RuneCost(req(r.itemId, where, "runes[].itemId"), req(r.name, where, "runes[].name"),
				req(r.qty, where, "runes[].qty")));
		}
		return new Spell(
			req(s.name, where, "name"),
			enumValue(Spellbook.class, s.spellbook, false, where, "spellbook"),
			s.baseMaxHit == null ? OptionalInt.empty() : OptionalInt.of(s.baseMaxHit),
			Optional.ofNullable(s.maxHitFormula),
			s.element == null ? Optional.empty() : Optional.of(enumValue(Element.class, s.element, false, where, "element")),
			req(s.magicLevel, where, "magicLevel"),
			s.slayerLevel == null ? OptionalInt.empty() : OptionalInt.of(s.slayerLevel),
			runes.build(),
			ints(s.requiredWeaponIds, where, "requiredWeaponIds"),
			requirements(s.requirements, where, "requirements"),
			req(s.multiTarget, where, "multiTarget"),
			s.targetAttribute == null ? Optional.empty()
				: Optional.of(enumValue(MonsterAttribute.class, s.targetAttribute, true, where, "targetAttribute")),
			strings(s.sources, where, "sources"));
	}

	// ---- requirements

	ImmutableList<Requirement> requirements(List<RequirementDto> list, String where, String field)
	{
		req(list, where, field);
		ImmutableList.Builder<Requirement> out = ImmutableList.builder();
		for (int n = 0; n < list.size(); n++)
		{
			out.add(requirement(req(list.get(n), where, field + "[" + n + "]"), where + " " + field + "[" + n + "]"));
		}
		return out.build();
	}

	Requirement requirement(RequirementDto r, String where)
	{
		RequirementType type = RequirementType.fromJson(req(r.type, where, "type"));
		if (type == null)
		{
			throw new DataLoadException(where + ": unknown requirement type \"" + r.type + "\"");
		}
		switch (type)
		{
			case SKILL:
				return new SkillRequirement(enumValue(Skill.class, r.skill, false, where, "skill"),
					req(r.level, where, "level"), req(r.boostable, where, "boostable"));
			case QUEST:
				return new QuestRequirement(req(r.quest, where, "quest"), resolveQuest(r.quest, r.questId),
					enumValue(QuestState.class, r.state, false, where, "state"));
			case DIARY:
				return new DiaryRequirement(enumValue(DiaryRegion.class, r.region, false, where, "region"),
					enumValue(DiaryTier.class, r.tier, false, where, "tier"));
			case ITEM:
				return new ItemRequirement(ints(r.itemIds, where, "itemIds"), req(r.quantity, where, "quantity"),
					Optional.ofNullable(r.name));
			case UNLOCK:
				return new VarbitRequirement(req(r.varbit, where, "varbit"), req(r.value, where, "value"));
			case SLAYER_UNLOCK:
				return new SlayerUnlockRequirement(req(r.unlockRow, where, "unlockRow"), req(r.name, where, "name"),
					req(r.gameval, where, "gameval"));
			case SPELLBOOK:
				return new SpellbookRequirement(enumValue(Spellbook.class, r.book, false, where, "book"));
			case COMBAT:
				return new CombatLevelRequirement(req(r.level, where, "level"));
			case MEMBERS:
				return MembersRequirement.INSTANCE;
			case ANY_OF:
				return new AnyOfRequirement(requirements(r.of, where, "of"));
			case UNKNOWN:
				return new UnknownRequirement(req(r.note, where, "note"));
			case RUNES:
			{
				ImmutableList.Builder<RuneCost> runes = ImmutableList.builder();
				List<JsonDto.RuneDto> list = req(r.runes, where, "runes");
				for (int n = 0; n < list.size(); n++)
				{
					JsonDto.RuneDto rune = req(list.get(n), where, "runes[" + n + "]");
					runes.add(new RuneCost(req(rune.itemId, where, "runes[" + n + "].itemId"),
						req(rune.name, where, "runes[" + n + "].name"), req(rune.qty, where, "runes[" + n + "].qty")));
				}
				return new RunesRequirement(runes.build());
			}
			case ASSUMPTION:
				return new AssumptionRequirement(enumValue(Assumption.class, r.assumption, false, where, "assumption"));
			default:
				throw new DataLoadException(where + ": unhandled requirement type " + type);
		}
	}

	private Optional<Quest> resolveQuest(String name, String questId)
	{
		Quest byName = questsByName.get(name);
		if (byName != null)
		{
			return Optional.of(byName);
		}
		if (questId != null)
		{
			try
			{
				return Optional.of(Quest.valueOf(questId));
			}
			catch (IllegalArgumentException e)
			{
				return Optional.empty();
			}
		}
		return Optional.empty();
	}

	// ---- helpers

	static <T> T req(T value, String where, String field)
	{
		if (value == null)
		{
			throw new DataLoadException(where + ": required field \"" + field + "\" is missing or null");
		}
		return value;
	}

	private static int key(Map<String, Integer> map, String key, String where, String field)
	{
		return req(map.get(key), where, field + "." + key);
	}

	private static ImmutableList<Integer> ints(List<Integer> list, String where, String field)
	{
		return copy(list, Function.identity(), where, field);
	}

	private static ImmutableList<String> strings(List<String> list, String where, String field)
	{
		return copy(list, Function.identity(), where, field);
	}

	private static <E extends Enum<E>> ImmutableList<E> enums(Class<E> type, List<String> list, boolean lowerCase,
		String where, String field)
	{
		return copy(list, raw -> enumValue(type, raw, lowerCase, where, field), where, field);
	}

	private static <T, R> ImmutableList<R> copy(List<T> list, Function<T, R> f, String where, String field)
	{
		req(list, where, field);
		ImmutableList.Builder<R> out = ImmutableList.builder();
		for (T t : list)
		{
			out.add(f.apply(req(t, where, field + "[]")));
		}
		return out.build();
	}

	static <E extends Enum<E>> E enumValue(Class<E> type, String raw, boolean lowerCase, String where, String field)
	{
		req(raw, where, field);
		String name = lowerCase ? raw.toUpperCase(Locale.ROOT) : raw;
		if (lowerCase && !raw.equals(raw.toLowerCase(Locale.ROOT)))
		{
			throw new DataLoadException(where + ": \"" + field + "\" value \"" + raw + "\" must be lower case");
		}
		try
		{
			return Enum.valueOf(type, name);
		}
		catch (IllegalArgumentException e)
		{
			throw new DataLoadException(where + ": \"" + field + "\" has unknown value \"" + raw + "\" (expected one of "
				+ Arrays.toString(type.getEnumConstants()) + ")");
		}
	}
}
