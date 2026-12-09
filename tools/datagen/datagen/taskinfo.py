"""Per-task items and tips (task-info.json) from the curated data/curated/task-info.json.

The curated file names items with selectors ({"name": ...} or {"namePattern": ...}) because one item often has
many cache ids (every slayer helmet recolour, each potion dose). They resolve here against the cache item
definitions, never noted or placeholder ids, and a selector that matches nothing is a curation error. Worn items
must also be equipment records, since they become gear-optimiser constraints.
"""

import re

from . import tasks as task_data

ROLES = ("PROTECTION", "FINISHING", "ACCESS", "WEAPON", "RECOMMENDED")
SUPPLY_IDS = ("antipoison", "antivenom", "poison-immunity", "cannon-base", "cannon-stand", "cannon-barrels",
	"cannon-furnace", "cannonballs", "cannon-quest", "prayer-restore", "potion-attack", "potion-strength",
	"potion-super-attack", "potion-super-strength", "potion-super-combat", "potion-ranging", "potion-magic",
	"imbued-heart", "saturated-heart")
WIKI = re.compile(r"^https://oldschool\.runescape\.wiki/w/\S+$")
SLUG = re.compile(r"^[a-z0-9]+(-[a-z0-9]+)*$")


class TaskInfoError(ValueError):
	pass


def resolve(selector, cache_items):
	"""Cache ids picked by one selector (sorted). Raises TaskInfoError when it picks nothing."""
	if "name" in selector:
		match = lambda name: name == selector["name"]  # noqa: E731
	elif "namePattern" in selector:
		pattern = re.compile(selector["namePattern"])
		match = lambda name: pattern.fullmatch(name) is not None  # noqa: E731
	else:
		raise TaskInfoError("selector needs name or namePattern: %r" % (selector,))
	ids = sorted(int(k) for k, rec in cache_items.items()
		if not rec.get("noted") and not rec.get("placeholder") and match(rec.get("name", "")))
	if not ids:
		raise TaskInfoError("selector matches no cache item: %r" % (selector,))
	return ids


def _resolve_all(selectors, cache_items):
	ids = set()
	for s in selectors:
		ids.update(resolve(s, cache_items))
	return sorted(ids)


def _unlock(cache, gameval):
	for row_id, name in cache["rowNames"].items():
		if name == gameval and cache["rows"].get(row_id, {}).get("table") == 117:
			return task_data._unlock_requirement(cache, int(row_id))
	raise TaskInfoError("no SlayerUnlock row named %r" % gameval)


def lint(doc, task_list, monster_keys, cache_items, equipment_ids, cache, check_requirement):
	"""Errors in the curated document (empty when valid). check_requirement(where, req) -> list of errors."""
	errors = []

	def err(where, msg):
		errors.append("%s: %s" % (where, msg))

	def selectors(where, sels):
		for s in sels:
			try:
				resolve(s, cache_items)
			except TaskInfoError as e:
				err(where, str(e))

	if doc.get("schemaVersion") != 1:
		err("task-info", "schemaVersion must be 1")
	seen_supplies = set()
	for s in doc.get("supplies", []):
		where = "supply %s" % s.get("id")
		seen_supplies.add(s.get("id"))
		if s.get("id") not in SUPPLY_IDS:
			err(where, "unknown supply id (the plugin looks supplies up by id)")
		for field in ("label", "reason"):
			if not s.get(field):
				err(where, "needs %s" % field)
		if not WIKI.match(s.get("source", "")):
			err(where, "source must be a wiki URL")
		selectors(where, s.get("items", []))
		for r in s.get("requirements", []):
			errors.extend(check_requirement(where, r))
		if not s.get("items") and not s.get("requirements"):
			err(where, "needs items or requirements")
	for missing in sorted(set(SUPPLY_IDS) - seen_supplies):
		err("supplies", "missing %s" % missing)

	known = {(t["id"], t["bossSublistId"]): t for t in task_list}
	holdable = {k for k, t in known.items() if (t["masters"] or t["bossSublistId"] is not None)
		and not (t["id"] == task_data.BOSS_TASK_ID and t["bossSublistId"] is None)}
	seen = set()
	for entry in doc.get("tasks", []):
		key = (entry.get("taskId"), entry.get("bossSublistId"))
		where = "task %s/%s" % key
		if key in seen:
			err(where, "duplicate entry")
		seen.add(key)
		task = known.get(key)
		if task is None:
			err(where, "no such task in tasks.json")
			continue
		if entry.get("name") != task["name"]:
			err(where, "name %r differs from tasks.json %r" % (entry.get("name"), task["name"]))
		if not WIKI.match(entry.get("source", "")):
			err(where, "source must be a wiki URL")
		ids = set()
		for item in entry.get("items", []):
			iwhere = "%s item %s" % (where, item.get("id"))
			if not SLUG.match(item.get("id", "")) or item["id"] in ids:
				err(iwhere, "id must be a unique slug")
			ids.add(item.get("id"))
			if item.get("role") not in ROLES:
				err(iwhere, "role must be one of %s" % (ROLES,))
			for field in ("label", "reason"):
				if not item.get(field):
					err(iwhere, "needs %s" % field)
			if not WIKI.match(item.get("source", "")):
				err(iwhere, "source must be a wiki URL")
			if item.get("role") != "WEAPON" and not item.get("worn") and not item.get("carried"):
				err(iwhere, "needs worn or carried items")
			selectors(iwhere, item.get("worn", []) + item.get("carried", []))
			for s in item.get("worn", []):
				try:
					if not set(resolve(s, cache_items)) & equipment_ids:
						err(iwhere, "worn selector %r has no equipment record (cannot be a gear constraint)" % (s,))
				except TaskInfoError:
					pass
			for k in item.get("monsterKeys", []):
				if k not in task["monsterKeys"]:
					err(iwhere, "monster %s is not a monster of the task" % k)
				if k not in monster_keys:
					err(iwhere, "monster %s is not in monsters.json" % k)
			if item.get("exemptBy") is not None:
				errors.extend(check_requirement(iwhere, item["exemptBy"]))
			if item.get("autoUnlock") is not None:
				try:
					_unlock(cache, item["autoUnlock"])
				except TaskInfoError as e:
					err(iwhere, str(e))
		for n in entry.get("notes", []):
			if not n.get("text") or not WIKI.match(n.get("source", "")):
				err(where, "note needs text and a wiki source: %r" % (n,))
	for missing in sorted(holdable - seen, key=lambda k: (k[0], k[1] or 0)):
		err("task %s/%s" % missing, "holdable task has no task-info entry")
	return errors


def build(doc, cache_items, cache, equipment_ids):
	"""The bundled task-info.json content (selectors resolved to ids, unlocks to requirements). Worn ids keep only
	equipment records and their variants: a cache id the equipment data lacks (a Nightmare Zone copy) cannot be a
	gear constraint."""
	supplies = [{"id": s["id"], "label": s["label"], "reason": s["reason"],
		"itemIds": _resolve_all(s.get("items", []), cache_items), "requirements": s.get("requirements", []),
		"source": s["source"]} for s in doc["supplies"]]
	entries = []
	for e in sorted(doc["tasks"], key=lambda e: (e["taskId"], e["bossSublistId"] or 0)):
		items = []
		for i in e.get("items", []):
			items.append({"id": i["id"], "role": i["role"], "label": i["label"], "reason": i["reason"],
				"wornItemIds": [x for x in _resolve_all(i.get("worn", []), cache_items) if x in equipment_ids],
				"carriedItemIds": _resolve_all(i.get("carried", []), cache_items),
				"quantity": i.get("quantity"), "monsterKeys": sorted(i.get("monsterKeys", [])),
				"exemptBy": i.get("exemptBy"),
				"autoUnlock": _unlock(cache, i["autoUnlock"]) if i.get("autoUnlock") else None,
				"source": i["source"]})
		entries.append({"taskId": e["taskId"], "bossSublistId": e["bossSublistId"], "name": e["name"],
			"source": e["source"], "items": items, "notes": e.get("notes", [])})
	return {"supplies": supplies, "tasks": entries}
