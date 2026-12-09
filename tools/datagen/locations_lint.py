#!/usr/bin/env python3
"""Validates the curated location and travel files (data/curated/travel.json, places.json, locations/*.json).

  python3 tools/datagen/locations_lint.py    # against the committed generated data and the cached wiki pages

build.py runs the same checks before writing locations.json / travel.json and stops on any error.
"""

import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from datagen import locations, sources  # noqa: E402
from datagen.http import Fetcher  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
CURATED = os.path.join(ROOT, "data", "curated")
DATA = os.path.join(ROOT, "src", "main", "resources", "com", "slayercompanion", "data")
CACHE_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".cache")

WIKI = re.compile(r"^https://oldschool\.runescape\.wiki/w/\S+$")
SLUG = re.compile(r"^[a-z0-9]+(-[a-z0-9]+)*$")
KINDS = {"SPELL", "ITEM", "TRANSPORT", "WALK"}
# Must match com.slayercompanion.data.requirement.Assumption (checked by tests/test_locations.py).
ASSUMPTIONS = {"HOUSE_FAIRY_RING"}
TRI = {"yes", "no", "unknown"}
SKILLS = {"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING", "WOODCUTTING",
	"FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE", "AGILITY", "THIEVING",
	"SLAYER", "FARMING", "RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING"}
REGIONS = {"ARDOUGNE", "DESERT", "FALADOR", "FREMENNIK", "KANDARIN", "KARAMJA", "KOUREND", "LUMBRIDGE", "MORYTANIA",
	"VARROCK", "WESTERN_PROVINCES", "WILDERNESS"}
TIERS = {"EASY", "MEDIUM", "HARD", "ELITE"}
BOOKS = {"STANDARD", "ANCIENT", "LUNAR", "ARCEUUS"}
QUEST_STATES = {"IN_PROGRESS", "FINISHED"}


class Lint:
	def __init__(self, items, quests):
		self.items = items
		self.quests = quests
		self.errors = []

	def err(self, where, msg):
		self.errors.append(where + ": " + msg)

	def item_id(self, where, item_id):
		rec = self.items.get(str(item_id), self.items.get(item_id))
		if rec is None:
			self.err(where, "item id %s is not in the cache" % item_id)
		elif rec.get("noted") or rec.get("placeholder"):
			self.err(where, "item id %s (%s) is a noted/placeholder id" % (item_id, rec.get("name")))

	def requirement(self, where, r):
		t = r.get("type")
		if t == "skill":
			if r.get("skill") not in SKILLS or not isinstance(r.get("level"), int) or "boostable" not in r:
				self.err(where, "bad skill requirement %s" % r)
		elif t == "quest":
			if not r.get("quest") or r.get("state") not in QUEST_STATES or not r.get("questId"):
				self.err(where, "bad quest requirement %s" % r)
			elif self.quests is not None and r["quest"] not in self.quests:
				self.err(where, "quest %r is not in the wiki Quest bucket" % r["quest"])
		elif t == "diary":
			if r.get("region") not in REGIONS or r.get("tier") not in TIERS:
				self.err(where, "bad diary requirement %s" % r)
		elif t == "item":
			if not r.get("itemIds") or not isinstance(r.get("quantity"), int) or r["quantity"] < 1 or not r.get("name"):
				self.err(where, "item requirement needs itemIds, quantity >= 1 and a name: %s" % r)
			for i in r.get("itemIds", []):
				self.item_id(where, i)
		elif t == "runes":
			if not r.get("runes"):
				self.err(where, "runes requirement without runes")
			for rune in r.get("runes", []):
				if not rune.get("name") or not isinstance(rune.get("qty"), int) or rune["qty"] < 1:
					self.err(where, "bad rune %s" % rune)
				self.item_id(where, rune.get("itemId"))
		elif t == "assumption":
			if r.get("assumption") not in ASSUMPTIONS:
				self.err(where, "unknown assumption %r" % r.get("assumption"))
		elif t == "spellbook":
			if r.get("book") not in BOOKS:
				self.err(where, "bad spellbook %s" % r)
		elif t == "combat":
			if not isinstance(r.get("level"), int):
				self.err(where, "bad combat requirement %s" % r)
		elif t == "members":
			pass
		elif t == "anyOf":
			if len(r.get("of") or []) < 2:
				self.err(where, "anyOf needs at least two alternatives")
			for inner in r.get("of", []):
				self.requirement(where + " anyOf", inner)
		elif t == "unknown":
			if not r.get("note"):
				self.err(where, "unknown requirement without a note")
		else:
			self.err(where, "requirement type %r is not allowed in location/travel data" % t)

	def requirements(self, where, reqs):
		if not isinstance(reqs, list):
			self.err(where, "requirements must be a list")
			return
		for n, r in enumerate(reqs):
			self.requirement("%s requirements[%d]" % (where, n), r)


def _coords(p):
	keys = [p.get("x"), p.get("y"), p.get("plane")]
	if all(k is None for k in keys):
		return "none"
	if all(isinstance(k, int) for k in keys):
		return "all"
	return "partial"


def row_now(loc, tables, page, flag):
	"""The table's own value of a flag for this location (None when the row is missing)."""
	row = locations._row(tables, page, loc["row"]) if "row" in loc else loc.get("table")
	return None if row is None else row.get(flag)


def lint(travel, places, task_files, tables, tasks, monsters, items, quests=None):
	"""Every problem found, as strings; empty when the curated files are valid."""
	lt = Lint(items, quests)
	methods = {}
	for n, m in enumerate(travel.get("methods", [])):
		where = "travel.json methods[%d] (%s)" % (n, m.get("id"))
		if not SLUG.match(m.get("id") or ""):
			lt.err(where, "id must be a lower-case slug")
		if m.get("id") in methods:
			lt.err(where, "duplicate id")
		methods[m.get("id")] = m
		for field in ("name", "destination"):
			if not m.get(field):
				lt.err(where, "missing " + field)
		if m.get("kind") not in KINDS:
			lt.err(where, "kind must be one of %s" % sorted(KINDS))
		if m.get("kind") == "WALK" and (m.get("arrival") is None or not (m.get("name") or "").startswith("Walk from ")):
			lt.err(where, "a WALK method is named 'Walk from <place>' and needs the place's wiki map arrival")
		if m.get("arrival") is not None and _coords(m["arrival"]) != "all":
			lt.err(where, "arrival needs integer x, y and plane, or null")
		if not WIKI.match(m.get("source") or ""):
			lt.err(where, "source must be a wiki URL")
		lt.requirements(where, m.get("requirements"))

	place_ids = {}
	for n, p in enumerate(places.get("places", [])):
		where = "places.json places[%d] (%s)" % (n, p.get("id"))
		if not SLUG.match(p.get("id") or "") or p.get("id") in place_ids:
			lt.err(where, "id must be a unique lower-case slug")
		place_ids[p.get("id")] = p
		if _coords(p) == "partial":
			lt.err(where, "x, y and plane must all be integers or all null")
		if not p.get("name") or not WIKI.match(p.get("source") or ""):
			lt.err(where, "needs a name and a wiki source")

	task_by_key = {(t["id"], t.get("bossSublistId")): t for t in tasks}
	used_methods, used_places = set(), set()
	for file_name, tf in task_files:
		where_file = "locations/" + file_name
		task = task_by_key.get((tf.get("taskId"), tf.get("bossSublistId")))
		if task is None:
			lt.err(where_file, "taskId %s / bossSublistId %s is not a task in tasks.json" % (
				tf.get("taskId"), tf.get("bossSublistId")))
			continue
		if not task["monsterKeys"]:
			lt.err(where_file, "the generic boss task has no monsters; curate the boss sub-task instead")
			continue
		page = tf.get("page")
		if page is not None and page not in tables:
			lt.err(where_file, "page %r was not loaded" % page)
		konar_areas = {a for m in task["masters"] for a in m.get("konarAreaIds", [])}
		ids, rows = set(), set()
		for n, loc in enumerate(tf.get("locations", [])):
			where = "%s locations[%d] (%s)" % (where_file, n, loc.get("id"))
			if not SLUG.match(loc.get("id") or "") or loc.get("id") in ids:
				lt.err(where, "id must be a unique lower-case slug")
			ids.add(loc.get("id"))
			if not loc.get("name"):
				lt.err(where, "missing name")
			pins, multi = [], None
			if "row" in loc:
				if page is None:
					lt.err(where, "row given but the file names no page")
				elif loc["row"] in rows:
					lt.err(where, "row used twice")
				else:
					rows.add(loc["row"])
					row = locations._row(tables, page, loc["row"])
					if row is None:
						lt.err(where, "row %r is not in the table of %s" % (loc["row"], page))
					else:
						pins = row["pins"]
						multi = row["multiCombat"]
			elif "table" in loc:
				t = loc["table"]
				if not WIKI.match(loc.get("tableSource") or ""):
					lt.err(where, "table facts need a tableSource wiki URL")
				for flag in ("multiCombat", "cannon", "safespot"):
					if t.get(flag) not in TRI:
						lt.err(where, "table.%s must be yes/no/unknown" % flag)
				if not isinstance(t.get("pins"), list) or "amount" not in t or "plane" not in t:
					lt.err(where, "table needs pins, amount and plane")
				pins = t.get("pins", [])
				multi = t.get("multiCombat")
			else:
				lt.err(where, "needs a table row or a table")
			for flag, fill in (loc.get("flags") or {}).items():
				fw = "%s flags.%s" % (where, flag)
				if flag not in locations.FLAGS:
					lt.err(fw, "only %s can be filled" % ", ".join(locations.FLAGS))
				elif not isinstance(fill, dict) or fill.get("value") not in ("yes", "no"):
					lt.err(fw, "needs a value yes or no")
				elif not WIKI.match(fill.get("source") or "") or not fill.get("quote"):
					lt.err(fw, "needs a wiki source and a quote")
				elif row_now(loc, tables, page, flag) not in (None, "unknown"):
					lt.err(fw, "the table already states %s; flags only fill unknown values" % flag)
				elif flag == "multiCombat":
					multi = fill["value"]
			keys = loc.get("monsterKeys") or []
			if not keys:
				lt.err(where, "needs monsterKeys")
			for key in keys:
				if key not in task["monsterKeys"]:
					lt.err(where, "monster %r is not a monster of task %s" % (key, task["id"]))
				elif key not in monsters:
					lt.err(where, "monster %r is not in monsters.json" % key)
			area = loc.get("konarAreaId")
			if area is not None and area not in konar_areas:
				lt.err(where, "konarAreaId %s is not one Konar assigns this task in" % area)
			for flag in ("wilderness", "taskOnly"):
				if not isinstance(loc.get(flag, False), bool):
					lt.err(where, flag + " must be true/false")
			burst = loc.get("goodForBursting")
			if burst is not None:
				if burst not in TRI:
					lt.err(where, "goodForBursting must be yes/no/unknown")
				if burst == "yes" and multi == "no":
					lt.err(where, "goodForBursting yes in a single-combat location")
				if burst == "yes" and not loc.get("burstingNote"):
					lt.err(where, "goodForBursting yes needs a burstingNote quoting the source")
			lt.requirements(where, loc.get("requirements", []))
			if loc.get("requirements") and not WIKI.match(loc.get("requirementsSource") or ""):
				lt.err(where, "requirements need a requirementsSource wiki URL")
			routes = loc.get("routes")
			if not isinstance(routes, list):
				lt.err(where, "routes must be a list")
				routes = []
			if routes and not WIKI.match(loc.get("routesSource") or ""):
				lt.err(where, "routes need a routesSource wiki URL")
			seen = set()
			for r_n, route in enumerate(routes):
				rw = "%s routes[%d]" % (where, r_n)
				if route.get("methodId") not in methods:
					lt.err(rw, "unknown method %r" % route.get("methodId"))
				if route.get("methodId") in seen:
					lt.err(rw, "method used twice")
				seen.add(route.get("methodId"))
				used_methods.add(route.get("methodId"))
				for place in route.get("path", []):
					used_places.add(place)
					if place not in place_ids:
						lt.err(rw, "unknown place %r" % place)
				enter_at = route.get("enterAt")
				if enter_at is not None:
					used_places.add(enter_at)
					if enter_at not in place_ids:
						lt.err(rw, "unknown enterAt place %r" % enter_at)
					elif _coords(place_ids[enter_at]) != "all":
						lt.err(rw, "enterAt place %r has no coordinates" % enter_at)
					if route.get("then") != "walk":
						lt.err(rw, "enterAt needs then walk")
				if route.get("then") not in ("walk", "enter"):
					lt.err(rw, "then must be walk or enter")
				if not isinstance(route.get("transitions"), int) or route["transitions"] < 0:
					lt.err(rw, "transitions must be a non-negative integer")
				if route.get("then") == "walk" and not pins:
					lt.err(rw, "then walk needs monster pins")
	for unused in sorted(set(methods) - used_methods):
		lt.err("travel.json", "method %r is not used by any route" % unused)
	for unused in sorted(set(place_ids) - used_places):
		lt.err("places.json", "place %r is not used by any route" % unused)
	return lt.errors


def main():
	fetcher = Fetcher(os.path.join(CACHE_DIR, "http"), offline=True)
	travel, places, task_files = locations.load_curated(CURATED)
	tables, _ = locations.load_tables(fetcher, task_files)
	with open(os.path.join(DATA, "tasks.json"), encoding="utf-8") as f:
		tasks = json.load(f)["tasks"]
	with open(os.path.join(DATA, "monsters.json"), encoding="utf-8") as f:
		monsters = {m["key"] for m in json.load(f)["monsters"]}
	with open(os.path.join(CACHE_DIR, "cache-items-%s.json" % sources.CACHE_RELEASE), encoding="utf-8") as f:
		items = json.load(f)
	quests, _ = sources.load_wiki_quests(fetcher)
	errors = lint(travel, places, task_files, tables, tasks, monsters, items, set(quests))
	for e in errors:
		print(e)
	print("%d curated task files, %d errors" % (len(task_files), len(errors)))
	return 1 if errors else 0


if __name__ == "__main__":
	sys.exit(main())
