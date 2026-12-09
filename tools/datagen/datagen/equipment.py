"""equipment.json: calc equipment stats, equip requirements, variants and curated effects.

Sources (docs/research/data-sources.md, findings in tools/datagen/README.md):
- stats, slot, speed, weapon category, two-handed: calc ``equipment.json`` (data only);
- equip requirements from two partial sources, combined by ``combine``:
  * cache item params 434/435 (skill index) with 436/437 (level). Only ~1,000 items carry them and
    some hold a level to *make* the item (Air battlestaff: Crafting 66). Params 438/439 occur on no
    item in release 2026-12-01-rev243, so there is no third pair;
  * the item's wiki page text about wielding/wearing it (``wikireqs``);
  plus data/curated/equipment-requirements-overrides.json for quest locks and conflicts;
- variant ids: calc ``equipment_aliases.json`` plus cache items with the same name and identical
  cache stat params as exactly one calc canonical item;
- effects: data/curated/equipment-effects.json.
"""

import collections
import json
import re

from . import selectors, sources, wikireqs

# Cache STAT param values index RuneLite's Skill enum in declaration order (checked against
# runelite-api 1.13.9: ATTACK=0 ... SAILING=23). Abyssal whip 434=0/436=70 is "70 Attack".
SKILLS = (
	"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING", "WOODCUTTING",
	"FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING", "HERBLORE", "AGILITY", "THIEVING",
	"SLAYER", "FARMING", "RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING")
REQUIREMENT_PAIRS = (("434", "436"), ("435", "437"))
# Cache item params that carry equipment stats. Meanings were found by correlating every calc record
# with its cache item: 0-4 attack stab/slash/crush/magic/ranged, 5-9 defence, 10 strength,
# 11 prayer, 12 ranged strength, 14 attack speed, 299 magic damage in tenths of a percent.
STAT_PARAMS = ("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "14", "299")
# "Players cannot equip items that require a base level they don't have."
# https://oldschool.runescape.wiki/w/Temporary_skill_boost
EQUIP_BOOSTABLE = False

SLOTS = ("HEAD", "CAPE", "NECK", "AMMO", "WEAPON", "BODY", "SHIELD", "LEGS", "HANDS", "FEET", "RING")


def category_key(category):
	"""Calc weapon category ("Stab Sword", "blunt") -> stable key ("STAB_SWORD", "BLUNT"); None if empty."""
	text = (category or "").strip()
	if not text:
		return None
	return re.sub(r"[^A-Z0-9]+", "_", text.upper()).strip("_")


def cache_levels(params):
	"""{SKILL: level} from cache item params, or (None, problem) when they are inconsistent (a level
	with no skill, an unknown skill index). Returns (levels, problem)."""
	params = params or {}
	out = {}
	for skill_param, level_param in REQUIREMENT_PAIRS:
		skill, level = params.get(skill_param), params.get(level_param)
		if skill is None and level is None:
			continue
		if skill is None or level is None:
			return None, "param %s/%s incomplete (%r/%r)" % (skill_param, level_param, skill, level)
		if not 0 <= skill < len(SKILLS):
			return None, "param %s skill index %r unknown" % (skill_param, skill)
		out[SKILLS[skill]] = level
	return out, None


def _meaningful(levels):
	# Level 1 is always met; the cache and the wiki differ on whether to state it.
	return {k: v for k, v in levels.items() if v > 1}


def combine(cache, wiki):
	"""Merge cache and wiki-text levels. Returns (levels or None for unknown, source).

	- both state the same levels -> "cache+wiki";
	- the wiki states everything the cache does and more (Boots of brimstone: the cache lacks Slayer 44
	  and Ranged 70) -> the wiki's, "wiki";
	- they conflict -> unknown, "conflict" (curate an override);
	- one source only -> that one; neither -> {} with "none".
	A cache value of None (inconsistent params) counts as a conflict unless the wiki states levels.
	"""
	wiki = _meaningful(wiki or {})
	if cache is None:
		return (wiki, "wiki") if wiki else (None, "conflict")
	cache = _meaningful(cache)
	if cache and wiki:
		if cache == wiki:
			return cache, "cache+wiki"
		if set(cache.items()) <= set(wiki.items()):
			return wiki, "wiki"
		return None, "conflict"
	if wiki:
		return wiki, "wiki"
	if cache:
		return cache, "cache"
	return {}, "none"


def to_requirements(levels):
	out = []
	for skill in SKILLS + ("COMBAT",):
		if skill not in levels:
			continue
		if skill == "COMBAT":
			out.append({"type": "combat", "level": levels[skill]})
		else:
			out.append({"type": "skill", "skill": skill, "level": levels[skill], "boostable": EQUIP_BOOSTABLE})
	return out


def cache_stat_fingerprint(params):
	params = params or {}
	return tuple(params.get(k, 0) for k in STAT_PARAMS)


def calc_stat_fingerprint(record):
	o, d, b = record["offensive"], record["defensive"], record["bonuses"]
	return (o["stab"], o["slash"], o["crush"], o["magic"], o["ranged"], d["stab"], d["slash"], d["crush"],
		d["magic"], d["ranged"], b["str"], b["prayer"], b["ranged_str"], record["speed"], b["magic_str"])


def canonical_map(aliases):
	"""Resolve calc alias chains so every alias points at a root id. Raises on a cycle."""
	out = {}
	for start in aliases:
		seen, cur = set(), start
		while cur in aliases:
			if cur in seen:
				raise ValueError("alias cycle at %d" % cur)
			seen.add(cur)
			cur = aliases[cur]
		if cur != start:
			out[start] = cur
	return out


def cache_variants(cache_items, calc_by_id, canonical):
	"""Equippable cache items the calc does not list, mapped to a calc canonical id when their name
	matches calc records and their cache stat params equal those of exactly one canonical.

	Returns (variants {id: canonicalId}, ambiguous [(id, name, candidate count)]).
	"""
	by_name = collections.defaultdict(list)
	for item_id, record in calc_by_id.items():
		by_name[record["name"]].append(item_id)
	variants, ambiguous = {}, []
	for item_id, item in sorted(cache_items.items()):
		if item_id in calc_by_id or item_id in canonical or item.get("wearPos1", -1) == -1:
			continue
		if item.get("noted") or item.get("placeholder"):
			continue
		candidates = by_name.get(item["name"])
		if not candidates:
			continue
		fingerprint = cache_stat_fingerprint(item.get("params"))
		matches = {canonical.get(c, c) for c in candidates
			if c in cache_items and cache_stat_fingerprint(cache_items[c].get("params")) == fingerprint}
		if len(matches) == 1:
			variants[item_id] = matches.pop()
		else:
			ambiguous.append((item_id, item["name"], len(matches)))
	return variants, ambiguous


class Diagnostics:
	def __init__(self):
		self.requirement_sources = collections.Counter()
		self.cache_problems = []            # (id, name, version, problem)
		self.conflicts = []                 # (id, name, version, cache levels, wiki levels) left unknown
		self.wiki_vs_cache = collections.Counter()  # agreement of the extractor where the cache has levels
		self.override_changes = []          # (id, name, before, after) for replace overrides
		self.add_onto_unknown = []          # (id, name) add-override on an unknown item
		self.quest_mentions = []            # (name, sentence) equip sentences naming a quest, no quest req
		self.stat_differences = []          # (id, name, version, field names) excluding speed-only
		self.speed_only_differences = 0
		self.alias_stat_differences = []    # (variant id, name, version, canonical id)
		self.ambiguous_cache_variants = []
		self.cache_variant_count = 0
		self.untagged_suspects = []         # (id, name, version)
		self.uncategorised_weapons = []     # (id, name, version)
		self.unknown_categories = set()
		self.aliases_without_target = []    # (variant id, missing root id)


_FINGERPRINT_FIELDS = ("atk stab", "atk slash", "atk crush", "atk magic", "atk ranged", "def stab", "def slash",
	"def crush", "def magic", "def ranged", "str", "prayer", "ranged str", "speed", "magic dmg")

# Names that look like they belong to an effect family; untagged matches are listed for review.
_EFFECT_HINTS = re.compile(
	r"slayer helm|black mask|salve|void|silverlight|darklight|arclight|emberlight|dragon hunter|leaf-bladed|broad|"
	r"keris|twisted bow|crystal (helm|body|legs|bow)|faerdhinen|inquisitor|obsidian|berserker neck|tome of|"
	r"smoke (battle|staff)|chainmace|craw's|webweaver|sceptre|trident|sanguinesti|tumeken|salamander|"
	r"blisterwood|ivandis|efaritay|slayer's staff", re.IGNORECASE)


def _same_name_cache(item_id, name, by_name, cache):
	"""Cache levels of the other versions of a page (degraded, poisoned, broken copies often carry
	none) when those versions agree; otherwise None."""
	found = {json.dumps(cache[d], sort_keys=True) for d in by_name[name] if d != item_id and cache.get(d)}
	return json.loads(found.pop()) if len(found) == 1 else None


def quest_requirement(name):
	return {"type": "quest", "quest": name, "questId": wikireqs.quest_id(name), "state": "FINISHED"}


def resolve_requirements(items, calc_by_id, cache, wiki, quests, overrides, diag):
	"""Set items[*]["requirements"] / ["requirementsSource"] / ["requirementCandidates"].

	cache: {id: levels or None}; wiki: {name: levels}; quests: {name: [quest names]}. Order: same-name
	cache inheritance, combine, wiki quest locks, fall back to the calc alias canonical when nothing is
	stated, then curated overrides.
	"""
	by_name = collections.defaultdict(list)
	for item_id, record in calc_by_id.items():
		by_name[record["name"]].append(item_id)
	for item_id, item in items.items():
		own = cache[item_id]
		if own == {}:
			own = _same_name_cache(item_id, item["name"], by_name, cache) or {}
		w = wiki.get(item["name"]) or {}
		if own:
			kind = "exact" if _meaningful(own) == _meaningful(w) else "none" if not w else "differs"
			diag.wiki_vs_cache[kind] += 1
		levels, source = combine(own, w)
		item["requirements"] = to_requirements(levels) if levels is not None else "unknown"
		item["requirementsSource"] = source
		if levels is not None and quests.get(item["name"]):
			item["requirements"] += [quest_requirement(q) for q in quests[item["name"]]]
			item["requirementsSource"] = ("wikiquest" if source == "none" else source + "+wikiquest")
		item["requirementCandidates"] = None
		if levels is None:
			item["requirementCandidates"] = {"cache": to_requirements(own) if own else [],
				"wiki": to_requirements(_meaningful(w))}
	for item_id, item in items.items():
		root = item["canonicalId"]
		if item["requirementsSource"] == "none" and root != item_id and items[root]["requirementsSource"] != "none":
			item["requirements"] = items[root]["requirements"]
			item["requirementsSource"] = "inherited:%d" % root
			item["requirementCandidates"] = items[root]["requirementCandidates"]

	calc_records = list(calc_by_id.values())
	for override in overrides:
		if not override.get("source") or not override.get("reason"):
			raise ValueError("requirement override needs source and reason: %r" % override["items"])
		for item_id in selectors.resolve_all(override["items"], calc_records):
			item = items[item_id]
			if override["mode"] == "replace":
				if item["requirements"] != override["requirements"]:
					diag.override_changes.append((item_id, item["name"], item["requirements"], override["requirements"]))
				item["requirements"] = list(override["requirements"])
				item["requirementsSource"] = "override"
				item["requirementCandidates"] = None
			elif override["mode"] == "add":
				if item["requirements"] == "unknown":
					diag.add_onto_unknown.append((item_id, item["name"]))
					continue
				item["requirements"] = item["requirements"] + [
					r for r in override["requirements"] if r not in item["requirements"]]
				item["requirementsSource"] += "+override"
			else:
				raise ValueError("override mode must be add or replace: %r" % override["mode"])
	# Overrides name base items; variants that inherited from them must see the result too.
	for item_id, item in items.items():
		if item["requirementsSource"].startswith("inherited:"):
			root = items[item["canonicalId"]]
			item["requirements"] = root["requirements"]
			item["requirementCandidates"] = root["requirementCandidates"]
	for item_id, item in items.items():
		if item["requirements"] == "unknown" and item["requirementCandidates"] is not None:
			c = item["requirementCandidates"]
			diag.conflicts.append((item_id, item["name"], item["version"], c["cache"], c["wiki"]))
		diag.requirement_sources[item["requirementsSource"].split(":")[0]] += 1


def build(calc, aliases, cache_items, wiki_pages, quest_pages, requirement_overrides, effects_cfg, style_categories):
	"""Returns (item list sorted by id, variants {str id: canonical id}, Diagnostics).

	wiki_pages: {item name: wikitext or None} for every calc item name; quest_pages: set of quest page
	names (wiki Quest bucket).
	"""
	diag = Diagnostics()
	calc_by_id = {r["id"]: r for r in calc}
	canonical = canonical_map({int(k): v for k, v in aliases.items()})
	# An alias whose root has no stats record cannot name a canonical item; keep the variant itself.
	diag.aliases_without_target = sorted((k, v) for k, v in canonical.items() if v not in calc_by_id)
	canonical = {k: v for k, v in canonical.items() if v in calc_by_id}

	items, cache = {}, {}
	for record in calc:
		item_id = record["id"]
		cache_item = cache_items.get(item_id)
		if cache_item is None:
			levels, problem = None, "item id not in the cache"
		else:
			levels, problem = cache_levels(cache_item.get("params"))
		if problem:
			diag.cache_problems.append((item_id, record["name"], record["version"], problem))
		cache[item_id] = levels
		if cache_item is not None:
			cache_fp, calc_fp = cache_stat_fingerprint(cache_item.get("params")), calc_stat_fingerprint(record)
			differing = [f for f, a, b in zip(_FINGERPRINT_FIELDS, cache_fp, calc_fp) if a != b]
			if differing == ["speed"]:
				diag.speed_only_differences += 1
			elif differing:
				diag.stat_differences.append((item_id, record["name"], record["version"], differing))
		category = category_key(record["category"])
		slot = record["slot"].upper()
		if slot not in SLOTS:
			raise ValueError("unknown slot %r on item %d" % (record["slot"], item_id))
		if slot == "WEAPON" and category is None:
			diag.uncategorised_weapons.append((item_id, record["name"], record["version"]))
		if category is not None and category not in style_categories:
			diag.unknown_categories.add(category)
		o, d, b = record["offensive"], record["defensive"], record["bonuses"]
		items[item_id] = {
			"id": item_id, "name": record["name"], "version": record["version"], "slot": slot,
			"offensive": {"stab": o["stab"], "slash": o["slash"], "crush": o["crush"], "magic": o["magic"],
				"ranged": o["ranged"]},
			"defensive": {"stab": d["stab"], "slash": d["slash"], "crush": d["crush"], "magic": d["magic"],
				"ranged": d["ranged"]},
			# Calc magic_str is tenths of a percent (occult necklace 50 = +5%).
			"bonuses": {"str": b["str"], "rangedStr": b["ranged_str"], "magicDmg": b["magic_str"] / 10.0,
				"prayer": b["prayer"]},
			"speed": record["speed"], "weaponCategory": category, "twoHanded": bool(record["isTwoHanded"]),
			"effects": [],
			"canonicalId": canonical.get(item_id, item_id),
			"source": sources.wiki_url(record["name"]),
		}

	wiki = {name: wikireqs.extract(text, name) for name, text in wiki_pages.items()}
	quests, skipped = {}, {}
	for name, text in wiki_pages.items():
		quests[name], skipped[name] = wikireqs.extract_quests(text, name, quest_pages)
	resolve_requirements(items, calc_by_id, cache, wiki, quests, requirement_overrides["overrides"], diag)
	for name in sorted(skipped):
		ids = [i for i in items.values() if i["name"] == name]
		if skipped[name] and not any(isinstance(i["requirements"], list)
			and any(r["type"] == "quest" for r in i["requirements"]) for i in ids):
			diag.quest_mentions.append((name, skipped[name][0]))

	for entry in effects_cfg["effects"]:
		if not entry.get("source"):
			raise ValueError("effect %s has no source" % entry["effect"])
		for item_id in selectors.resolve_all(entry["items"], calc):
			if entry["effect"] not in items[item_id]["effects"]:
				items[item_id]["effects"].append(entry["effect"])
	for item in items.values():
		item["effects"].sort()
		if not item["effects"] and _EFFECT_HINTS.search(item["name"]):
			diag.untagged_suspects.append((item["id"], item["name"], item["version"]))

	for variant, root in sorted(canonical.items()):
		if variant in calc_by_id and calc_stat_fingerprint(calc_by_id[variant]) != calc_stat_fingerprint(calc_by_id[root]):
			diag.alias_stat_differences.append((variant, calc_by_id[variant]["name"], calc_by_id[variant]["version"], root))
	# canonicalId means "stat-identical base item": owned ids are mapped to it, so a broken Barrows piece (0)
	# aliased to the undamaged one would be rated as working gear. Requirements were inherited above already.
	for variant, _, _, _ in diag.alias_stat_differences:
		items[variant]["canonicalId"] = variant
	stat_aliases = {k: v for k, v in canonical.items() if k not in items or items[k]["canonicalId"] == v}

	extra, diag.ambiguous_cache_variants = cache_variants(cache_items, calc_by_id, stat_aliases)
	diag.cache_variant_count = len(extra)
	variants = dict(stat_aliases)
	variants.update(extra)
	return [items[k] for k in sorted(items)], {str(k): v for k, v in sorted(variants.items())}, diag

