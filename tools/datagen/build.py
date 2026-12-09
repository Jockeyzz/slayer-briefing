#!/usr/bin/env python3
"""Regenerate the plugin's bundled game data. See tools/datagen/README.md.

  python3 tools/datagen/build.py              # use cached responses, fetch what is missing
  python3 tools/datagen/build.py --offline    # cache only; fail if anything is missing
  python3 tools/datagen/build.py --refresh-wiki   # re-fetch wiki responses (pinned sources never change)
"""

import argparse
import json
import os
import re
import sys

import locations_lint
from datagen import ammo, collision, crosscheck, equipment, locations, monsters, normalise, report, runes, sources, spells, styles, tasks, \
	taskinfo
from datagen.http import Fetcher

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
CACHE_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".cache")
OUTPUT_DIR = os.path.join(ROOT, "src", "main", "resources", "com", "slayercompanion", "data")
CURATED = os.path.join(ROOT, "data", "curated")
OVERRIDES = os.path.join(CURATED, "task-overrides.json")
REPORT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "report.md")
SCHEMA_VERSION = 1


def read_json(path):
	with open(path, "r", encoding="utf-8") as f:
		return json.load(f)


def write_json(path, data):
	"""Stable formatting: sorted keys, two-space indent, trailing newline, so diffs stay meaningful."""
	text = json.dumps(data, indent=2, sort_keys=True, ensure_ascii=False) + "\n"
	with open(path, "w", encoding="utf-8") as f:
		f.write(text)


# Versions that are not the normal encounter: unused cache entries, Nightmare Zone copies and the
# one-time quest fights of bosses that have a post-quest version.
_NOT_NORMAL = re.compile(r"unused|nightmare-zone|(?<!post-)\bquest\b")


def representative(task, monster_records, overrides, default_versions):
	"""The variant default advice uses. Curated choice first; otherwise, among monsters named like
	the task, drop unused / Nightmare Zone copies, then prefer the wiki's default version of the page,
	then the lowest combat level, then the first key. None (reported) if no monster is named like it.
	"""
	ident = (task["id"], task["bossSublistId"])
	for rep in overrides["representatives"]:
		if (rep["taskId"], rep.get("bossSublistId")) == ident:
			if rep["monsterKey"] not in task["monsterKeys"]:
				raise ValueError("representative %s is not a monster of task %s" % (rep["monsterKey"], ident))
			return rep["monsterKey"]

	# Boss names come with or without a leading "The" ("The Kalphite Queen", "The Whisperer").
	def name_key(name):
		return normalise.task_name_key(re.sub(r"^the\s+", "", name, flags=re.IGNORECASE))

	wanted = name_key(task["name"])
	named = [k for k in task["monsterKeys"] if name_key(monster_records[k]["name"]) == wanted]
	normal = [k for k in named if not _NOT_NORMAL.search(k)]
	candidates = normal or named
	if not candidates:
		return None
	return min(candidates, key=lambda k: (k not in default_versions, monster_records[k]["combatLevel"], k))


def main(argv):
	parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("--offline", action="store_true", help="never touch the network")
	parser.add_argument("--refresh-wiki", action="store_true", help="re-fetch wiki responses")
	args = parser.parse_args(argv)
	if args.offline and args.refresh_wiki:
		parser.error("--offline and --refresh-wiki exclude each other")

	fetcher = Fetcher(os.path.join(CACHE_DIR, "http"), offline=args.offline,
		refresh_prefixes=(sources.WIKI_API,) if args.refresh_wiki else ())
	with open(OVERRIDES, "r", encoding="utf-8") as f:
		overrides = json.load(f)

	cache = sources.load_cache(fetcher, CACHE_DIR)
	calc = sources.load_dps_monsters(fetcher)
	wiki_rows, wiki_fetched_at = sources.load_wiki_monsters(fetcher)

	task_map, master_ids = tasks.build_tasks(cache)
	monster_records, members, diag = monsters.build_monsters(calc, wiki_rows, cache, task_map, overrides)
	for task in task_map.values():
		ident = (task["id"], task["bossSublistId"])
		task["monsterKeys"] = sorted(k for k, found in members.items() if ident in found)
	for task in task_map.values():
		task["representative"] = representative(task, monster_records, overrides, diag.default_versions)

	master_list = [{"id": mid, "name": enum, "display": display, "sharesListOf": None,
		"source": "cache:%s SlayerMasterTask rows named %s_*" % (sources.CACHE_RELEASE, prefix)}
		for mid, (enum, display, prefix) in sorted(master_ids.items())]
	for alias in overrides["masterAliases"]:
		master_list.append({"id": None, "name": alias["master"], "display": alias["display"],
			"sharesListOf": alias["sharesListOf"], "source": alias["source"]})

	checks = crosscheck.run(fetcher, task_map)

	cache_items = sources.load_cache_items(fetcher, CACHE_DIR)
	calc_equipment, calc_aliases, calc_spells = sources.load_dps_equipment(fetcher)
	module_source, styles_fetched_at = sources.load_wikitext(fetcher, styles.MODULE_PAGE)
	style_categories = styles.build(module_source)
	item_pages, items_fetched_at = sources.load_wiki_pages(fetcher, [e["name"] for e in calc_equipment])
	quest_pages, quests_fetched_at = sources.load_wiki_quests(fetcher)
	item_list, variants, eq_diag = equipment.build(calc_equipment, calc_aliases, cache_items, item_pages,
		set(quest_pages),
		read_json(os.path.join(CURATED, "equipment-requirements-overrides.json")),
		read_json(os.path.join(CURATED, "equipment-effects.json")), style_categories)
	spell_rows, spells_fetched_at = sources.load_wiki_spells(fetcher)
	spell_list, skipped_spells = spells.build(calc_spells, spell_rows, cache_items,
		read_json(os.path.join(CURATED, "spell-rules.json")), calc_equipment)
	ammo_pages, ammo_fetched_at = sources.load_wiki_pages(fetcher, ammo.PAGES + runes.PAGES)
	ammo_weapons, ammo_diag = ammo.build(ammo_pages, read_json(os.path.join(CURATED, "ammo-rules.json")), item_list)
	rune_data = runes.build(ammo_pages, read_json(os.path.join(CURATED, "rune-sources.json")), spell_list,
		cache_items, item_list)
	travel_curated, places_curated, location_files = locations.load_curated(CURATED)
	location_tables, tables_fetched_at = locations.load_tables(fetcher, location_files)
	errors = locations_lint.lint(travel_curated, places_curated, location_files, location_tables,
		list(task_map.values()), set(monster_records), cache_items, set(quest_pages))
	if errors:
		raise SystemExit("curated location data is invalid:\n  " + "\n  ".join(errors))
	task_info_doc = read_json(os.path.join(CURATED, "task-info.json"))

	def check_requirement(where, req):
		lt = locations_lint.Lint(cache_items, set(quest_pages))
		lt.requirement(where, req)
		return lt.errors

	equipment_ids = {i["id"] for i in item_list} | set(int(k) for k in variants)
	errors = taskinfo.lint(task_info_doc, list(task_map.values()), set(monster_records), cache_items, equipment_ids,
		cache, check_requirement)
	if errors:
		raise SystemExit("curated task info is invalid:\n  " + "\n  ".join(errors))
	task_info = taskinfo.build(task_info_doc, cache_items, cache, equipment_ids)
	collision_map = collision.CollisionMap.from_zip(fetcher.fetch(collision.COLLISION_MAP_URL)[0])
	edges, teleports = collision.parse_transports(
		fetcher.fetch(collision.SHORTEST_PATH_RESOURCES + name + ".tsv")[0].decode("utf-8")
		for name in collision.TRANSPORT_FILES)
	path_map = collision.PathMap(collision_map, edges, teleports)
	location_list, method_list, uncurated_rows = locations.build(travel_curated, places_curated, location_files,
		location_tables, path_map)
	wiki_fetched_at = max([wiki_fetched_at, styles_fetched_at, spells_fetched_at, items_fetched_at, quests_fetched_at,
		ammo_fetched_at] + checks.fetched_at + tables_fetched_at)

	task_list = sorted(task_map.values(), key=lambda t: (t["id"], t["bossSublistId"] or 0))
	monster_list = [monster_records[k] for k in sorted(monster_records)]
	os.makedirs(OUTPUT_DIR, exist_ok=True)
	write_json(os.path.join(OUTPUT_DIR, "monsters.json"), {
		"schemaVersion": SCHEMA_VERSION, "monsters": monster_list, "unknowns": monsters.unknowns(monster_records)})
	write_json(os.path.join(OUTPUT_DIR, "tasks.json"), {
		"schemaVersion": SCHEMA_VERSION, "tasks": task_list, "konarAreas": tasks.konar_areas(cache),
		"masters": master_list})
	write_json(os.path.join(OUTPUT_DIR, "data-version.json"), {
		"schemaVersion": SCHEMA_VERSION,
		"sources": {"dpsCalcCommit": sources.DPS_CALC_COMMIT, "cacheRelease": sources.CACHE_RELEASE,
			"wikiFetchedAt": wiki_fetched_at},
		"counts": {"monsters": len(monster_list), "tasks": len(task_list), "items": len(item_list),
			"spells": len(spell_list), "weaponCategories": len(style_categories), "ammoWeapons": len(ammo_weapons),
			"locations": len(location_list), "travelMethods": len(method_list)}})
	write_json(os.path.join(OUTPUT_DIR, "equipment.json"), {
		"schemaVersion": SCHEMA_VERSION, "items": item_list, "variants": variants})
	write_json(os.path.join(OUTPUT_DIR, "weapon-styles.json"), {
		"schemaVersion": SCHEMA_VERSION, "categories": style_categories, "source": styles.SOURCE,
		"notes": "3rd Age longsword uses the 2h Sword options despite its Slash Sword category (Weapons/Categories)."})
	write_json(os.path.join(OUTPUT_DIR, "spells.json"), {"schemaVersion": SCHEMA_VERSION, "spells": spell_list})
	write_json(os.path.join(OUTPUT_DIR, "ammo.json"), {"schemaVersion": SCHEMA_VERSION, "weapons": ammo_weapons})
	write_json(os.path.join(OUTPUT_DIR, "locations.json"), {"schemaVersion": SCHEMA_VERSION,
		"estimateRule": locations.ESTIMATE_RULE, "locations": location_list})
	write_json(os.path.join(OUTPUT_DIR, "travel.json"), {"schemaVersion": SCHEMA_VERSION,
		"estimateRule": locations.ESTIMATE_RULE, "methods": method_list})
	task_info["schemaVersion"] = SCHEMA_VERSION
	write_json(os.path.join(OUTPUT_DIR, "task-info.json"), task_info)
	rune_data["schemaVersion"] = SCHEMA_VERSION
	write_json(os.path.join(OUTPUT_DIR, "runes.json"), rune_data)
	report.write(REPORT, task_list, monster_records, diag, checks,
		report.equipment_lines(item_list, variants, eq_diag, style_categories, spell_list, skipped_spells)
		+ ammo.report_lines(ammo_weapons, ammo_diag)
		+ locations.report_lines(location_list, uncurated_rows, task_list))
	print("monsters: %d, tasks: %d, items: %d, spells: %d, network requests: %d -> %s"
		% (len(monster_list), len(task_list), len(item_list), len(spell_list), fetcher.network_requests,
			os.path.relpath(OUTPUT_DIR, ROOT)))
	return 0


if __name__ == "__main__":
	sys.exit(main(sys.argv[1:]))
