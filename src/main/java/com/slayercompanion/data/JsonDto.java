package com.slayercompanion.data;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.Map;

/**
 * Raw shapes of the bundled JSON files, filled by Gson and converted to the immutable models by {@link DataConverter}.
 * Field names are the JSON keys ({@code docs/research/data-schema.md}); every field may be null until checked.
 */
final class JsonDto
{
	private JsonDto()
	{
	}

	static final class MonstersFile
	{
		Integer schemaVersion;
		List<MonsterDto> monsters;
	}

	static final class MonsterDto
	{
		String key;
		String name;
		String version;
		List<Integer> npcIds;
		Integer combatLevel;
		Integer size;
		Integer attackSpeed;
		Map<String, Integer> skills;
		Map<String, Integer> offensive;
		Map<String, Integer> defensive;
		List<String> attributes;
		WeaknessDto weakness;
		List<String> attackStyles;
		List<String> attackStylesRaw;
		String maxHit;
		String poison;
		String poisonRaw;
		Integer slayerLevel;
		Double slayerXp;
		String cannonImmune;
		String burnImmunity;
		List<Integer> taskIds;
		String source;
	}

	static final class WeaknessDto
	{
		String element;
		Integer percent;
	}

	static final class TasksFile
	{
		Integer schemaVersion;
		List<TaskDto> tasks;
		List<KonarAreaDto> konarAreas;
		List<MasterDto> masters;
	}

	static final class TaskDto
	{
		Integer id;
		String name;
		Integer bossSublistId;
		Boolean isBoss;
		Integer slayerLevel;
		Integer combatLevel;
		List<RequirementDto> otherRequirements;
		ExtensionDto extension;
		List<MasterAssignmentDto> masters;
		List<String> monsterKeys;
		String representative;
		String source;
	}

	static final class ExtensionDto
	{
		RequirementDto unlock;
		Integer min;
		Integer max;
		Boolean additive;
	}

	static final class MasterAssignmentDto
	{
		String master;
		Integer weight;
		Integer min;
		Integer max;
		RequirementDto unlock;
		List<Integer> konarAreaIds;
		List<ModifierDto> modifiers;
	}

	static final class ModifierDto
	{
		String modifier;
		Integer min;
		Integer max;
	}

	static final class KonarAreaDto
	{
		Integer id;
		String name;
		String text;
		List<RequirementDto> requirements;
		String source;
	}

	static final class MasterDto
	{
		Integer id;
		String name;
		String display;
		String sharesListOf;
		String source;
	}

	static final class RequirementDto
	{
		String type;
		String skill;
		Integer level;
		Boolean boostable;
		String quest;
		String questId;
		String state;
		String region;
		String tier;
		List<Integer> itemIds;
		Integer quantity;
		String varbit;
		Integer value;
		Integer unlockRow;
		String name;
		String gameval;
		String book;
		List<RequirementDto> of;
		String note;
		List<RuneDto> runes;
		String assumption;
	}

	static final class EquipmentFile
	{
		Integer schemaVersion;
		List<ItemDto> items;
		Map<String, Integer> variants;
	}

	static final class ItemDto
	{
		Integer id;
		String name;
		String version;
		String slot;
		Map<String, Integer> offensive;
		Map<String, Integer> defensive;
		BonusesDto bonuses;
		Integer speed;
		String weaponCategory;
		Boolean twoHanded;
		/** A list of requirements, or the string {@code "unknown"}. */
		JsonElement requirements;
		String requirementsSource;
		CandidatesDto requirementCandidates;
		List<String> effects;
		Integer canonicalId;
		String source;
	}

	static final class BonusesDto
	{
		Integer str;
		Integer rangedStr;
		Double magicDmg;
		Integer prayer;
	}

	static final class CandidatesDto
	{
		List<RequirementDto> cache;
		List<RequirementDto> wiki;
	}

	static final class WeaponStylesFile
	{
		Integer schemaVersion;
		Map<String, CategoryDto> categories;
	}

	static final class CategoryDto
	{
		String name;
		String combat;
		List<StyleDto> styles;
	}

	static final class StyleDto
	{
		String name;
		String attackType;
		String rangedType;
		String stance;
		List<String> experience;
		Map<String, Integer> boost;
		String boostRaw;
		String description;
	}

	static final class SpellsFile
	{
		Integer schemaVersion;
		List<SpellDto> spells;
	}

	static final class SpellDto
	{
		String name;
		String spellbook;
		Integer baseMaxHit;
		String maxHitFormula;
		String element;
		Integer magicLevel;
		Integer slayerLevel;
		List<RuneDto> runes;
		List<Integer> requiredWeaponIds;
		List<RequirementDto> requirements;
		Boolean multiTarget;
		String targetAttribute;
		List<String> sources;
	}

	static final class RuneDto
	{
		Integer itemId;
		String name;
		Integer qty;
	}

	static final class LocationsFile
	{
		Integer schemaVersion;
		String estimateRule;
		List<LocationDto> locations;
	}

	static final class LocationDto
	{
		String id;
		Integer taskId;
		Integer bossSublistId;
		String name;
		Integer konarAreaId;
		List<String> monsterKeys;
		Integer spawnCount;
		String multiCombat;
		String cannon;
		String safespot;
		String goodForBursting;
		Boolean wilderness;
		Boolean taskOnly;
		List<RequirementDto> requirements;
		List<RouteDto> travel;
		String source;
		String routesSource;
		List<TileDto> points;
		String pointsFrom;
		String pointsSource;
	}

	static final class RouteDto
	{
		String methodId;
		Double walkSeconds;
		Integer walkTiles;
		Integer transitions;
		Boolean walkComplete;
		Boolean surfaceComplete;
	}

	static final class TravelFile
	{
		Integer schemaVersion;
		String estimateRule;
		List<TravelMethodDto> methods;
	}

	static final class TravelMethodDto
	{
		String id;
		String name;
		String kind;
		String destination;
		TileDto arrival;
		Double castSeconds;
		List<RequirementDto> requirements;
		String source;
	}

	static final class TileDto
	{
		Integer x;
		Integer y;
		Integer plane;
	}

	static final class AmmoFile
	{
		Integer schemaVersion;
		List<AmmoWeaponDto> weapons;
	}

	static final class AmmoWeaponDto
	{
		Integer id;
		String name;
		Boolean firesAmmo;
		List<Integer> ammoIds;
		String rule;
		String source;
	}

	static final class RunesFile
	{
		Integer schemaVersion;
		List<CombinationRuneDto> combinationRunes;
		List<RuneSourceDto> itemSources;
	}

	static final class CombinationRuneDto
	{
		Integer id;
		String name;
		List<Integer> counts;
	}

	static final class RuneSourceDto
	{
		Integer itemId;
		String name;
		List<Integer> provides;
	}

	static final class VersionFile
	{
		Integer schemaVersion;
		Map<String, String> sources;
		Map<String, Integer> counts;
	}

	static final class TaskInfoFile
	{
		Integer schemaVersion;
		List<SupplyDto> supplies;
		List<TaskInfoDto> tasks;
	}

	static final class SupplyDto
	{
		String id;
		String label;
		String reason;
		List<Integer> itemIds;
		List<RequirementDto> requirements;
		String source;
	}

	static final class TaskInfoDto
	{
		Integer taskId;
		Integer bossSublistId;
		String name;
		String source;
		List<TaskItemDto> items;
		List<NoteDto> notes;
	}

	static final class TaskItemDto
	{
		String id;
		String role;
		String label;
		String reason;
		List<Integer> wornItemIds;
		List<Integer> carriedItemIds;
		String quantity;
		List<String> monsterKeys;
		RequirementDto exemptBy;
		RequirementDto autoUnlock;
		String source;
	}

	static final class NoteDto
	{
		String text;
		String source;
	}
}
