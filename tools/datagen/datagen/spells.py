"""spells.json: combat spells that deal damage.

Sources: calc ``spells.json`` (name, base max hit, spellbook, element), wiki Bucket
``infobox_spell`` (Magic level, Slayer level, rune cost), data/curated/spell-rules.json (quest
unlocks, required weapons, area of effect, target restrictions), cache item names for rune ids.
"""

import json
import re

from . import selectors, sources

SPELLBOOKS = {"standard": "STANDARD", "ancient": "ANCIENT", "arceuus": "ARCEUUS", "lunar": "LUNAR"}
_RUNE = re.compile(r"<sup>(\d+)</sup>\s*\[\[File:[^|\]]+\|[^|\]]*\|link=([^\]|]+)\]\]")


def parse_runes(cost):
	"""Wiki infobox cost markup -> [(rune item name, quantity)] in order of appearance."""
	return [(name.strip(), int(qty)) for qty, name in _RUNE.findall(cost or "")]


def item_id_by_name(cache_items, name):
	"""The one inventory item (not noted, not a placeholder) with this exact name. Runes exist as several
	ids (minigame copies such as 11697 "Blood rune"); the real one is the Grand Exchange tradeable id."""
	candidates = [i for i, it in cache_items.items() if it["name"] == name and not it.get("noted")
		and not it.get("placeholder")]
	if len(candidates) > 1:
		candidates = [i for i in candidates if cache_items[i].get("geTradeable")]
	if len(candidates) != 1:
		raise ValueError("cannot resolve item %r to one id: %s" % (name, sorted(candidates)))
	return candidates[0]


def _selects(rule, spell):
	sel = rule["spells"]
	if "name" in sel and spell["name"] != sel["name"]:
		return False
	if "namePattern" in sel and not re.fullmatch(sel["namePattern"], spell["name"]):
		return False
	if "spellbook" in sel and spell["spellbook"] != sel["spellbook"]:
		return False
	return spell["name"] not in sel.get("exclude", ())


def build(calc_spells, bucket_rows, cache_items, rules, calc_equipment):
	by_page = {}
	for row in bucket_rows:
		by_page.setdefault(row["page_name"], []).append(row)
	out, skipped = [], []
	formula_spells = {r["spells"].get("name") for r in rules["rules"] if r.get("maxHitFormula")}
	for spell in sorted(calc_spells, key=lambda s: s["name"]):
		if spell["max_hit"] <= 0 and spell["name"] not in formula_spells:
			skipped.append(spell["name"])
			continue
		rows = by_page.get(spell["name"], [])
		if len(rows) != 1:
			raise ValueError("expected one infobox_spell row for %s, got %d" % (spell["name"], len(rows)))
		info = json.loads(rows[0]["json"])
		runes = [{"itemId": item_id_by_name(cache_items, name), "name": name, "qty": qty}
			for name, qty in parse_runes(info.get("cost"))]
		if not runes:
			raise ValueError("no runes parsed for %s" % spell["name"])
		book = SPELLBOOKS[spell["spellbook"]]
		record = {
			"name": spell["name"], "spellbook": book,
			"baseMaxHit": spell["max_hit"] if spell["max_hit"] > 0 else None, "maxHitFormula": None,
			"element": spell["element"].upper() if spell["element"] else None,
			"magicLevel": int(info["level"]),
			"slayerLevel": int(info["slayerlevel"]) if info.get("slayerlevel") else None,
			"runes": runes, "requiredWeaponIds": [], "requirements": [], "multiTarget": False,
			"targetAttribute": None,
			"sources": ["calc:" + sources.DPS_CALC_COMMIT, sources.wiki_url(spell["name"])],
		}
		for rule in rules["rules"]:
			if not _selects(rule, record):
				continue
			if not rule.get("source"):
				raise ValueError("spell rule without source: %r" % rule["spells"])
			record["requirements"] += [r for r in rule.get("requirements", []) if r not in record["requirements"]]
			if "requiredWeapons" in rule:
				record["requiredWeaponIds"] = selectors.resolve_all(rule["requiredWeapons"], calc_equipment)
			for field in ("multiTarget", "targetAttribute", "maxHitFormula"):
				if field in rule:
					record[field] = rule[field]
			if rule["source"] not in record["sources"]:
				record["sources"].append(rule["source"])
		out.append(record)
	return out, skipped
