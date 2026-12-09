"""Slayer tasks, masters and Konar areas from the game cache DB tables (+ curated overrides)."""

from . import normalise
from .sources import CACHE_RELEASE

# Column indices: see the dbtable column names stored in the cache extract ("tables") and
# docs/research/slayer-task-detection.md.
TASK_ID, TASK_MIN_COMBAT, TASK_STATS_ALL, TASK_STATS_ANY, TASK_NAME_UPPER, TASK_EXTENSION, TASK_EXTENSION_ADD = \
	0, 1, 2, 3, 10, 15, 16
MT_MASTER, MT_TASK, MT_WEIGHT, MT_MIN, MT_MAX, MT_AREAS, MT_UNLOCK, MT_MODIFIER = 0, 1, 2, 3, 4, 5, 6, 7
AREA_ID, AREA_TEXT, AREA_NAME, AREA_STATS_ALL, AREA_STATS_ANY, AREA_QUESTS = 0, 2, 3, 5, 6, 7
SUB_TABLE, SUB_BOSS_ID, SUB_TASK = 0, 1, 4
UNLOCK_NAME = 3
MODIFIER_ID, MODIFIER_NAME = 0, 1

# Boss tasks: SLAYER_TARGET holds 98 and SLAYER_TARGET_BOSSID picks the SlayerTaskSublist row
# (core SlayerPlugin#updateTask; docs/research/slayer-task-detection.md).
BOSS_TASK_ID = 98
BOSS_SUBTABLE = 1

# Stat indices in cache STAT columns follow RuneLite's Skill enum order (checked against the
# runelite-api 1.13.9 jar: 18 = SLAYER, 23 = SAILING).
SKILLS = ("ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING", "WOODCUTTING",
	"FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE", "AGILITY", "THIEVING",
	"SLAYER", "FARMING", "RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING")
SLAYER_SKILL = 18

# SlayerMasterTask rows are named "<master>_<task>" in the cache's dbrow gamevals; the prefix names
# the master behind each numeric COL_MASTER_ID. "leagues" rows are seasonal-only and skipped.
MASTER_PREFIXES = {
	"turael": ("TURAEL", "Turael"), "spria": ("SPRIA", "Spria"), "mazchna": ("MAZCHNA", "Mazchna"),
	"vannaka": ("VANNAKA", "Vannaka"), "chaeldar": ("CHAELDAR", "Chaeldar"), "konar": ("KONAR", "Konar quo Maten"),
	"nieve": ("NIEVE", "Nieve"), "duradel": ("DURADEL", "Duradel"), "krystillia": ("KRYSTILIA", "Krystilia"),
	"mortimer": ("MORTIMER", "Mortimer"),
}
SKIPPED_MASTER_PREFIXES = ("leagues",)


def _rows(cache, table):
	return sorted((r for r in cache["rows"].values() if r["table"] == table), key=lambda r: r["id"])


def _value(row, col, index=0):
	values = row["values"][col] if col < len(row["values"]) else None
	return values[index] if values and index < len(values) else None


def _skill_requirements(pairs):
	"""[level, stat, level, stat, ...] -> list of skill Requirements."""
	reqs = []
	for i in range(0, len(pairs or []), 2):
		reqs.append({"type": "skill", "skill": SKILLS[pairs[i + 1]], "level": pairs[i], "boostable": False})
	return reqs


def _unlock_requirement(cache, unlock_row):
	"""A SlayerUnlock dbrow as a Requirement. How its bit maps to a varbit is resolved later."""
	row = cache["rows"][str(unlock_row)]
	return {"type": "slayerUnlock", "unlockRow": unlock_row, "name": _value(row, UNLOCK_NAME),
		"gameval": cache["rowNames"].get(str(unlock_row))}


def master_ids(cache):
	"""COL_MASTER_ID -> (enum, display, row-name prefix), derived from the row-name prefixes and checked for consistency."""
	found = {}
	for row in _rows(cache, 114):
		prefix = cache["rowNames"][str(row["id"])].split("_", 1)[0]
		master_id = _value(row, MT_MASTER)
		if found.setdefault(master_id, prefix) != prefix:
			raise ValueError("master id %d has rows named %s and %s" % (master_id, found[master_id], prefix))
	result = {}
	for master_id, prefix in found.items():
		if prefix in SKIPPED_MASTER_PREFIXES:
			continue
		if prefix not in MASTER_PREFIXES:
			raise ValueError("unknown slayer master prefix '%s' (id %d): add it to MASTER_PREFIXES" % (prefix, master_id))
		result[master_id] = MASTER_PREFIXES[prefix] + (prefix,)
	return result


def konar_areas(cache):
	areas = []
	for row in _rows(cache, 115):
		reqs = _skill_requirements(row["values"][AREA_STATS_ALL])
		if row["values"][AREA_STATS_ANY]:
			reqs.append({"type": "anyOf", "of": _skill_requirements(row["values"][AREA_STATS_ANY])})
		if row["values"][AREA_QUESTS]:
			reqs.append({"type": "unknown", "note": "cache quest requirement ids %s" % row["values"][AREA_QUESTS]})
		areas.append({"id": _value(row, AREA_ID), "name": _value(row, AREA_NAME), "text": _value(row, AREA_TEXT),
			"requirements": reqs, "source": "cache:%s dbrow %d" % (CACHE_RELEASE, row["id"])})
	return sorted(areas, key=lambda a: a["id"])


def _modifiers(cache, triplets):
	names = {_value(r, MODIFIER_ID): _value(r, MODIFIER_NAME) for r in _rows(cache, 131)}
	return [{"modifier": names[triplets[i]], "min": triplets[i + 1], "max": triplets[i + 2]}
		for i in range(0, len(triplets or []), 3)]


def build_tasks(cache):
	"""Task records keyed by (taskId, bossSublistId), without monsters yet."""
	masters = master_ids(cache)
	area_ids = {r["id"]: _value(r, AREA_ID) for r in _rows(cache, 115)}
	by_row = {}
	for row in _rows(cache, 113):
		task_id = _value(row, TASK_ID)
		if task_id is None or task_id < 0:
			continue  # boss sub-task rows (reached through the sublist below) and an unnamed stub row
		by_row[row["id"]] = _task_record(cache, row, task_id, None)
	for row in _rows(cache, 116):
		if _value(row, SUB_TABLE) != BOSS_SUBTABLE:
			raise ValueError("unexpected SlayerTaskSublist subtable %s" % _value(row, SUB_TABLE))
		task_row = cache["rows"][str(_value(row, SUB_TASK))]
		record = _task_record(cache, task_row, BOSS_TASK_ID, _value(row, SUB_BOSS_ID))
		record["source"] += " via sublist dbrow %d" % row["id"]
		by_row[task_row["id"]] = record
	for row in _rows(cache, 114):
		master = masters.get(_value(row, MT_MASTER))
		if master is None:
			continue
		task = by_row[_value(row, MT_TASK)]
		unlock = _value(row, MT_UNLOCK)
		entry = {"master": master[0], "weight": _value(row, MT_WEIGHT),
			"min": normalise.amount(_value(row, MT_MIN)), "max": normalise.amount(_value(row, MT_MAX)),
			"unlock": _unlock_requirement(cache, unlock) if unlock else None,
			"konarAreaIds": sorted(area_ids[a] for a in (row["values"][MT_AREAS] or [])),
			"modifiers": _modifiers(cache, row["values"][MT_MODIFIER])}
		task["masters"].append(entry)
	tasks = {}
	for record in by_row.values():
		record["masters"].sort(key=lambda m: m["master"])
		tasks[(record["id"], record["bossSublistId"])] = record
	return tasks, masters


def _task_record(cache, row, task_id, boss_id):
	values = row["values"]
	all_stats = _skill_requirements(values[TASK_STATS_ALL])
	slayer = [r for r in all_stats if r["skill"] == "SLAYER"]
	other = [r for r in all_stats if r["skill"] != "SLAYER"]
	if values[TASK_STATS_ANY]:
		other.append({"type": "anyOf", "of": _skill_requirements(values[TASK_STATS_ANY])})
	extension = None
	for col, additive in ((TASK_EXTENSION, False), (TASK_EXTENSION_ADD, True)):
		ext = values[col]
		if ext:
			extension = {"unlock": _unlock_requirement(cache, ext[0]), "min": ext[1], "max": ext[2],
				"additive": additive}
	return {
		"id": task_id,
		"name": _value(row, TASK_NAME_UPPER),
		"bossSublistId": boss_id,
		"isBoss": boss_id is not None,
		# An absent requirement in the cache means none: level 1 Slayer, combat 0 (the column default).
		"slayerLevel": slayer[0]["level"] if slayer else 1,
		"combatLevel": _value(row, TASK_MIN_COMBAT) or 0,
		"otherRequirements": other,
		"extension": extension,
		"masters": [],
		"source": "cache:%s dbrow %d (%s)" % (CACHE_RELEASE, row["id"], cache["rowNames"].get(str(row["id"]))),
	}

