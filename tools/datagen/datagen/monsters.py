"""monsters.json: DPS-calculator combat stats joined with wiki infobox fields and task membership.

Filter rule: a monster version is kept only if it counts for at least one slayer task, i.e. one of
its NPC ids carries cache param 50, or its wiki slayer_category names a task, or a curated override
adds it (boss sub-tasks, tasks no NPC is tagged for).
"""

import collections

from . import normalise
from .sources import wiki_url

# The wiki's "Bosses" category is not a task of its own: boss sub-tasks are curated per boss.
IGNORED_CATEGORIES = {"bosses", "no", "none"}


class Diagnostics:
	def __init__(self):
		self.unmatched_categories = collections.Counter()
		self.param_unknown_task = collections.Counter()
		self.wiki_id_collisions = []
		self.calc_without_wiki = []
		self.wiki_only_members = []
		self.key_collisions = []
		self.wiki_only_memberships = []
		self.unresolved_override_pages = []
		# Keys whose wiki row is the page's default version (the infobox's first tab).
		self.default_versions = set()


def _index_wiki(rows):
	by_id = collections.defaultdict(list)
	for row in rows:
		for npc_id in normalise.id_list(row.get("id")):
			by_id[npc_id].append(row)
	for matches in by_id.values():
		matches.sort(key=lambda r: (r["page_name"], r.get("version_anchor") or ""))
	return by_id


def _wiki_row_for(calc, by_id, diag):
	"""The wiki row describing a calc record: same NPC id, preferring the same page and version.

	Several wiki versions can share an NPC id (e.g. a boss's phases), so the id alone is ambiguous.
	"""
	matches = by_id.get(calc["id"], [])
	if len(matches) <= 1:
		return matches[0] if matches else None
	exact = [r for r in matches
		if r["page_name"] == calc["name"] and (r.get("version_anchor") or "") == (calc["version"] or "")]
	if exact:
		return exact[0]
	diag.wiki_id_collisions.append((calc["id"], calc["name"] + " / " + calc["version"],
		[r["page_name"] + " #" + (r.get("version_anchor") or "") for r in matches]))
	return matches[0]


def _category_tasks(tasks):
	by_name = {}
	for (task_id, boss_id), task in tasks.items():
		if boss_id is None:
			by_name[normalise.task_name_key(task["name"])] = task_id
	return by_name


def _override_memberships(overrides, wiki_rows, diag):
	"""page_name -> {(taskId, bossSublistId)} from task-overrides.json extraMonsters."""
	pages = {r["page_name"] for r in wiki_rows}
	result = collections.defaultdict(set)
	for extra in overrides["extraMonsters"]:
		for page in extra["pages"]:
			if page not in pages:
				diag.unresolved_override_pages.append(page)
			result[page].add((extra["taskId"], extra.get("bossSublistId")))
	return result


def build_monsters(calc_monsters, wiki_rows, cache, tasks, overrides):
	diag = Diagnostics()
	wiki_by_id = _index_wiki(wiki_rows)
	category_tasks = _category_tasks(tasks)
	regular_task_ids = {task_id for (task_id, boss_id) in tasks if boss_id is None}
	param_task = {}
	for npc_id, npc in cache["npcs"].items():
		if npc["task"] in regular_task_ids:
			param_task[int(npc_id)] = npc["task"]
		else:
			diag.param_unknown_task[npc["task"]] += 1
	override_members = _override_memberships(overrides, wiki_rows, diag)
	excluded = _excluded_memberships(overrides)
	applied = set()

	category_cache = {}

	def wiki_memberships(wiki_row):
		"""Tasks named by a wiki row's slayer_category (+ curated pages); computed once per row."""
		if id(wiki_row) not in category_cache:
			found = set()
			for category in wiki_row.get("slayer_category") or []:
				cleaned = normalise.clean_text(category)
				if cleaned.lower() in IGNORED_CATEGORIES:
					continue
				task_id = category_tasks.get(normalise.task_name_key(cleaned))
				if task_id is None:
					diag.unmatched_categories[cleaned] += 1
				else:
					found.add((task_id, None))
			category_cache[id(wiki_row)] = found | override_members.get(wiki_row["page_name"], set())
		return category_cache[id(wiki_row)]

	def memberships(npc_ids, wiki_row):
		param_found = {(param_task[i], None) for i in npc_ids if i in param_task}
		return param_found | (wiki_memberships(wiki_row) if wiki_row else set()), param_found

	monsters = {}
	members = {}
	used_wiki_rows = set()
	for calc in sorted(calc_monsters, key=lambda m: (m["name"], m["version"], m["id"])):
		wiki_row = _wiki_row_for(calc, wiki_by_id, diag)
		npc_ids = sorted(set(normalise.id_list(wiki_row.get("id")) if wiki_row else []) | {calc["id"]})
		found, param_found = memberships(npc_ids, wiki_row)
		if not found:
			continue
		if wiki_row is None:
			diag.calc_without_wiki.append(calc["name"] + " / " + calc["version"])
		else:
			used_wiki_rows.add(id(wiki_row))
		key = normalise.monster_key(calc["name"], calc["version"])
		if key in monsters:
			diag.key_collisions.append(key)
			key += "@" + str(calc["id"])
		applied.update((key, m) for m in excluded.get(key, set()) & found)
		found = found - excluded.get(key, set())
		if not found:
			continue
		for membership in found - param_found:
			if membership[1] is None:
				diag.wiki_only_memberships.append((key, membership[0]))
		monsters[key] = _record(key, calc, wiki_row, npc_ids, found)
		if wiki_row and wiki_row.get("default_version"):
			diag.default_versions.add(key)
		members[key] = found
	for row in wiki_rows:
		if id(row) in used_wiki_rows:
			continue
		found, _ = memberships(normalise.id_list(row.get("id")), row)
		if found:
			diag.wiki_only_members.append(
				(row["page_name"], row.get("version_anchor"), sorted(t for t, _ in found)))
	unused = sorted((k, t) for k, ts in excluded.items() for t in ts if (k, t) not in applied)
	if unused:
		raise ValueError("task-overrides.json excludedMonsters names memberships that do not exist: %r" % unused)
	return monsters, members, diag


def _excluded_memberships(overrides):
	"""monster key -> {(taskId, bossSublistId)} from task-overrides.json excludedMonsters: monsters a source marks as
	not counting for a task although the cache or a wiki category puts them in it (quest-only monsters)."""
	result = collections.defaultdict(set)
	for entry in overrides.get("excludedMonsters", []):
		for key in entry["monsterKeys"]:
			result[key].add((entry["taskId"], entry.get("bossSublistId")))
	return result


def _record(key, calc, wiki_row, npc_ids, found):
	wiki_row = wiki_row or {}
	styles, styles_raw = normalise.attack_styles(calc.get("style"))
	poison_raw = normalise.plain_text(wiki_row.get("poisonous"))
	skills, off, defn = calc["skills"], calc["offensive"], calc["defensive"]
	page = wiki_row.get("page_name") or calc["name"]
	anchor = wiki_row.get("version_anchor") or calc["version"] or None
	return {
		"key": key,
		"name": calc["name"],
		"version": calc["version"] or None,
		"npcIds": npc_ids,
		"combatLevel": calc["level"],
		"size": calc["size"],
		"attackSpeed": calc["speed"],
		"skills": {"hp": skills["hp"], "atk": skills["atk"], "str": skills["str"], "def": skills["def"],
			"magic": skills["magic"], "ranged": skills["ranged"]},
		"offensive": {"atk": off["atk"], "str": off["str"], "ranged": off["ranged"], "rangedStr": off["ranged_str"],
			"magic": off["magic"], "magicStr": off["magic_str"]},
		"defensive": {"stab": defn["stab"], "slash": defn["slash"], "crush": defn["crush"], "magic": defn["magic"],
			"light": defn["light"], "standard": defn["standard"], "heavy": defn["heavy"],
			"flatArmour": defn["flat_armour"]},
		"attributes": sorted(calc["attributes"]),
		"weakness": normalise.weakness(calc.get("weakness")),
		"attackStyles": styles,
		"attackStylesRaw": styles_raw,
		"maxHit": normalise.max_hit_text(wiki_row.get("max_hit"), calc.get("max_hit")),
		"poison": normalise.poison(poison_raw),
		"poisonRaw": poison_raw,
		"slayerLevel": wiki_row.get("slayer_level"),
		"slayerXp": wiki_row.get("slayer_experience"),
		"cannonImmune": normalise.tri_state_immune(wiki_row.get("cannon_immune")),
		"burnImmunity": normalise.burn_immunity(calc["immunities"].get("burn")),
		"taskIds": sorted({task_id for task_id, _ in found}),
		"source": wiki_url(page, anchor),
	}


UNKNOWN_CHECKS = (
	("poison", lambda m: m["poison"] == "UNKNOWN"),
	("cannonImmune", lambda m: m["cannonImmune"] == "unknown"),
	("attackStyles", lambda m: not m["attackStyles"]),
	("slayerLevel", lambda m: m["slayerLevel"] is None),
	("slayerXp", lambda m: m["slayerXp"] is None),
	("maxHit", lambda m: not m["maxHit"]),
)


def unknowns(monsters):
	return [{"key": key, "field": field} for key in sorted(monsters) for field, check in UNKNOWN_CHECKS
		if check(monsters[key])]
