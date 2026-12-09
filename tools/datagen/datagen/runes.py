"""runes.json: what can stand in for a spell's runes.

Sources (OSRS Wiki):
- ``Combination runes`` ("List of combination runes"): each combination rune and the runes it is made of. The
  page states that combination runes "simultaneously count as one of each type of the runes required to make
  them".
- ``Elemental staves`` ("All elemental staves"): the staves that provide an unlimited amount of a rune.
- ``data/curated/rune-sources.json``: other items whose pages state they provide unlimited runes (Kodai wand,
  twinflame staff, charged tomes).

Rune names resolve to item ids through the rune ids spells.json already uses, else the only unnoted (and, among
several, tradeable) cache item of that name; anything else is an error (the generator never guesses an id).
"""

import re

from datagen import selectors, sources

PAGES = ("Combination runes", "Elemental staves")

_PLINKT = re.compile(r"\{\{plinkt\|([^|}]+)")
_PLINKP = re.compile(r"\{\{plinkp\|([^|}]+)")


def _table_after(text, heading):
	start = text.index(heading)
	return text[start:]


def parse_combination_runes(text):
	"""[(combination rune name, [component rune names])] from the list table."""
	out = []
	body = _table_after(text, "==List of combination runes==")
	body = body[:body.index("\n|}")]
	for row in re.split(r"\n\|-", body):
		name = _PLINKT.search(row)
		if not name:
			continue
		components = [c.strip() for c in _PLINKP.findall(row) if c.strip().endswith(" rune")]
		out.append((name.group(1).strip(), components))
	return out


def parse_staves(text):
	"""[(staff name, [rune names])] from the "All elemental staves" tables."""
	out = []
	body = _table_after(text, "==All elemental staves==")
	body = body[:body.index("==", len("==All elemental staves=="))]
	for row in re.split(r"\n\|-", body):
		runes = [r.strip() for r in _PLINKP.findall(row)]
		for staff in _PLINKT.findall(row):
			out.append((staff.strip(), runes))
	return out


def rune_ids(spell_list, cache_items):
	"""{rune name: item id}: the ids spells.json uses, then unique unnoted cache items by name."""
	known = {}
	for spell in spell_list:
		for rune in spell["runes"]:
			known[rune["name"]] = rune["itemId"]

	def resolve(name):
		if name in known:
			return known[name]
		ids = [i for i, item in cache_items.items() if item.get("name") == name and not item.get("noted")
			and not item.get("placeholder")]
		if len(ids) > 1:
			# Minigame and quest copies share the name but are untradeable separate items.
			ids = [i for i in ids if cache_items[i].get("tradeable")]
		if len(ids) != 1:
			raise ValueError("rune %r resolves to %d cache items %r; add it to a spell or curate it" % (name, len(ids), ids))
		return ids[0]
	return resolve


def build(pages, curated, spell_list, cache_items, equipment_items):
	"""Returns {"combinationRunes": [...], "itemSources": [...]}, sorted by id."""
	resolve = rune_ids(spell_list, cache_items)
	combos = []
	for name, components in parse_combination_runes(pages["Combination runes"]):
		if len(components) < 2:
			raise ValueError("combination rune %s has components %r" % (name, components))
		combos.append({"id": resolve(name), "name": name, "counts": sorted(resolve(c) for c in components),
			"source": sources.wiki_url("Combination runes")})

	by_name = {}
	for item in equipment_items:
		by_name.setdefault(item["name"], []).append(item)
	item_sources = {}

	def add(item, runes, source):
		entry = item_sources.setdefault(item["id"], {"itemId": item["id"], "name": item["name"],
			"version": item["version"], "provides": [], "source": source})
		entry["provides"] = sorted(set(entry["provides"]) | {resolve(r) for r in runes})

	for staff, runes in parse_staves(pages["Elemental staves"]):
		if not by_name.get(staff):
			raise ValueError("staff %r from Elemental staves is not in equipment.json" % staff)
		for item in by_name[staff]:
			add(item, runes, sources.wiki_url("Elemental staves"))
	for entry in curated["sources"]:
		if not entry.get("source") or not entry.get("reason"):
			raise ValueError("rune source needs source and reason: %r" % entry)
		for item_id in selectors.resolve_all(entry["items"], equipment_items):
			add(next(i for i in equipment_items if i["id"] == item_id), entry["runes"], entry["source"])
	return {"combinationRunes": sorted(combos, key=lambda c: c["id"]),
		"itemSources": sorted(item_sources.values(), key=lambda s: s["itemId"])}
