"""ammo.json: which ammunition each bow and crossbow can fire.

Sources (OSRS Wiki):
- ``Arrows``: arrow rows with the Ranged level of the bow they need and, for ogre arrows, the only bows
  that fire them ("Bow type" column).
- ``Ammunition``: bolt, javelin and dart rows with their level ("equivalent to the weapon requirement to
  use that ammunition") and footnotes "Only able to be fired by [[X]]" / "in [[Castle Wars]]".
- ``Bow`` ("List of bows") and ``Crossbow (weapon)`` ("Ammunition table"): per weapon "Up to [[X]]",
  "Uses charges", "None" or the ammunition it fires.
- ``data/curated/ammo-rules.json``: weapons whose ammo cell is prose the parser does not read
  (Dorgeshuun crossbow, ogre bows) and ammunition the tables omit but a page equates with a listed one.

A weapon fires an ammunition item when the ammunition is exclusive to it, or when the ammunition is not
exclusive to other weapons and the weapon's rule allows it ("up to" = same kind, level not above the named
ammunition's level). Weapons the tables do not name inherit from their stat canonical; the rest are left
out (unknown) and reported.
"""

import re

from datagen import sources

PAGES = ("Ammunition", "Arrows", "Bow", "Crossbow (weapon)")
WEAPON_CATEGORIES = ("BOW", "CROSSBOW")

_PLINKT = re.compile(r"\{\{plinkt\|([^|}]+)")
_LINK = re.compile(r"\[\[([^\]|#]+)(?:#[^\]|]*)?(?:\|[^\]]*)?\]\]")
_LEVEL = re.compile(r"^\s*(\d+)")
_FIRED_BY = re.compile(r"Only able to be fired (by|in) ([^<|}]*)")
_SECTION = re.compile(r"^==\s*([^=]+?)\s*==\s*$", re.M)


class Diagnostics:
	def __init__(self):
		self.unparsed_weapon_cells = []    # (weapon name, cell text)
		self.unresolved_links = []         # (weapon name, link target)
		self.unknown_weapons = []          # (id, name, version)
		self.inherited = []                # (id, name, version, canonical id)
		self.ammo_without_items = []       # wiki ammunition names with no equipment record
		self.unfired_ammo = []             # (id, name, version) ammo-slot items with ranged stats no weapon fires


def _cells(row):
	"""Cells of one wikitable row: ``|a||b`` and ``|a`` lines, attributes dropped."""
	out = []
	for line in row.split("\n"):
		line = line.strip()
		if not line.startswith("|") or line.startswith("|-") or line.startswith("|}"):
			continue
		for cell in line[1:].split("||"):
			out.append(cell.strip())
	return out


def _rows(table_text):
	return [r for r in re.split(r"\n\|-", table_text)]


def _tables(text):
	"""Every ``{| ... |}`` block (tables on these pages are not nested)."""
	return re.findall(r"\{\|.*?\n\|\}", text, re.S)


def _section(text, title):
	parts = _SECTION.split(text)
	for i in range(1, len(parts) - 1, 2):
		if parts[i].strip() == title:
			return parts[i + 1]
	raise ValueError("section %r not found" % title)


def _norm(name):
	return name.strip().replace("_", " ").lower()


def _level(cell):
	m = _LEVEL.match(cell)
	return int(m.group(1)) if m else None


def parse_arrows(text):
	"""{arrow name: {"kind", "level", "exclusive"}} from the Arrows page tables (regular and seeking)."""
	out = {}
	for table in _tables(text):
		for row in _rows(table):
			cells = _cells(row)
			if len(cells) < 4 or not _PLINKT.match(cells[0]):
				continue
			name = _PLINKT.match(cells[0]).group(1).strip()
			bow_type, level = cells[2], _level(cells[3])
			if level is None:
				continue
			exclusive = None
			links = [l.strip() for l in _LINK.findall(bow_type)]
			# A plain "<Tree> or stronger" / "All" means "any bow strong enough"; a list of linked bows is
			# either the "up to dragon arrows" bows (same as the level rule) or an exclusive list (ogre arrows).
			if links and " or " in bow_type and "stronger" not in bow_type:
				exclusive = links
			out[name] = {"kind": "ARROW", "level": level, "exclusive": exclusive}
	return out


def parse_ammunition(text):
	"""{name: {"kind", "level", "exclusive"}} for bolts, javelins and darts on the Ammunition page."""
	out = {}
	for section, kind in (("Bolts", "BOLT"), ("Javelins", "JAVELIN"), ("Darts", "DART")):
		for line in _section(text, section).split("\n"):
			m = _PLINKT.search(line)
			if not line.startswith("|") or not m:
				continue
			cells = line[1:].split("||")
			level = _level(cells[1]) if len(cells) > 1 else None
			if level is None:
				continue
			exclusive = None
			fired = _FIRED_BY.search(line)
			if fired:
				# "in [[Castle Wars]]" names a place, not a weapon: no weapon in the data fires it.
				exclusive = [l.strip() for l in _LINK.findall(fired.group(2))] if fired.group(1) == "by" else []
			out[m.group(1).strip()] = {"kind": kind, "level": level, "exclusive": exclusive}
	return out


def parse_weapon_table(text, section):
	"""[(weapon page name, ammo cell)] from a bow/crossbow list table."""
	out = []
	for table in _tables(_section(text, section)):
		for row in _rows(table):
			cells = _cells(row)
			if len(cells) < 4 or not _PLINKT.match(cells[1]):
				continue
			out.append((_PLINKT.match(cells[1]).group(1).strip(), cells[3]))
	return out


def _resolve_ammo(target, ammo):
	"""Ammunition names a link target stands for: an exact or singular/plural name, or a whole kind."""
	key = _norm(target)
	by_norm = {_norm(n): n for n in ammo}
	for candidate in (key, key[:-1] if key.endswith("s") else key + "s"):
		if candidate in by_norm:
			return [by_norm[candidate]]
	kinds = {"javelin": "JAVELIN", "javelins": "JAVELIN"}
	if key in kinds:
		return sorted(n for n, a in ammo.items() if a["kind"] == kinds[key])
	return None


def weapon_rule(name, cell, ammo, diag):
	"""("NOTHING", None, text) | ("UP_TO", (kind, level), text) | ("LIST", [names], text) | None when unparsed."""
	text = re.sub(r"<br\s*/?>", ", ", cell).strip()
	if text in ("Uses charges", "None"):
		return ("NOTHING", None, text)
	m = re.match(r"^Up to (\[\[[^\]]+\]\])s?$", text)
	if m:
		target = _LINK.match(m.group(1)).group(1)
		names = _resolve_ammo(target, ammo)
		if not names or len(names) != 1:
			diag.unresolved_links.append((name, target))
			return None
		named = ammo[names[0]]
		return ("UP_TO", (named["kind"], named["level"]), text)
	leftover = re.sub(r"[,\s]", "", _LINK.sub("", re.sub(r"\]\]s\b", "]]", text)))
	if leftover:
		diag.unparsed_weapon_cells.append((name, cell))
		return None
	names = []
	for target in _LINK.findall(text):
		resolved = _resolve_ammo(target, ammo)
		if not resolved:
			diag.unresolved_links.append((name, target))
			return None
		names += resolved
	return ("LIST", names, text)


def fires(weapon_name, rule, ammo_name, info):
	"""Exclusive ammunition goes only to its weapons (all of it, unless a curated list is the full answer);
	other ammunition follows the weapon's rule."""
	kind, payload = rule[0], rule[1]
	exclusive = info["exclusive"]
	if exclusive is not None:
		if _norm(weapon_name) not in {_norm(e) for e in exclusive}:
			return False
		return ammo_name in payload if kind == "CURATED" else kind != "NOTHING"
	if kind == "UP_TO":
		return info["kind"] == payload[0] and info["level"] is not None and info["level"] <= payload[1]
	if kind in ("LIST", "CURATED"):
		return ammo_name in payload
	return False


def build(pages, curated, equipment_items):
	"""Returns (weapon records sorted by id, Diagnostics). pages: {page title: wikitext}."""
	diag = Diagnostics()
	ammo = parse_arrows(pages["Arrows"])
	ammo.update(parse_ammunition(pages["Ammunition"]))

	for entry in curated["ammunition"]:
		if not entry.get("source") or not entry.get("reason"):
			raise ValueError("curated ammunition needs source and reason: %r" % entry)
		for name in entry["ammo"]:
			ammo[name] = {"kind": entry["kind"], "level": entry.get("level"), "exclusive": entry["exclusive"]}
	for alias in curated["aliases"]:
		if not alias.get("source") or not alias.get("reason"):
			raise ValueError("ammo alias needs source and reason: %r" % alias)
		base = ammo[alias["sameAs"]]
		for name in alias["ammo"]:
			ammo[name] = dict(base)

	rules, sources_by_weapon = {}, {}
	for page, section in (("Bow", "List of bows"), ("Crossbow (weapon)", "Ammunition table")):
		for name, cell in parse_weapon_table(pages[page], section):
			rule = weapon_rule(name, cell, ammo, diag)
			if rule is not None:
				rules[_norm(name)] = rule
				sources_by_weapon[_norm(name)] = sources.wiki_url(page)
	for entry in curated["weapons"]:
		if not entry.get("source") or not entry.get("reason"):
			raise ValueError("ammo weapon rule needs source and reason: %r" % entry)
		for n in entry["ammo"]:
			if n not in ammo:
				raise ValueError("curated ammo %r for %s is not a known ammunition" % (n, entry["weapon"]))
		rules[_norm(entry["weapon"])] = ("CURATED", list(entry["ammo"]), "curated: " + entry["reason"])
		sources_by_weapon[_norm(entry["weapon"])] = entry["source"]
	diag.unparsed_weapon_cells = [(n, c) for n, c in diag.unparsed_weapon_cells if _norm(n) not in rules]
	diag.unresolved_links = [(n, t) for n, t in diag.unresolved_links if _norm(n) not in rules]

	ammo_items = {}
	for item in equipment_items:
		if item["slot"] == "AMMO":
			ammo_items.setdefault(item["name"], []).append(item["id"])
	diag.ammo_without_items = sorted(n for n in ammo if n not in ammo_items)

	by_id = {i["id"]: i for i in equipment_items}
	weapons, fired_ids = [], set()
	for item in equipment_items:
		if item["slot"] != "WEAPON" or item["weaponCategory"] not in WEAPON_CATEGORIES:
			continue
		key, origin = _norm(item["name"]), None
		if key not in rules and item["canonicalId"] != item["id"]:
			canonical = by_id[item["canonicalId"]]
			if _norm(canonical["name"]) in rules:
				key, origin = _norm(canonical["name"]), canonical["id"]
		if key not in rules:
			diag.unknown_weapons.append((item["id"], item["name"], item["version"]))
			continue
		rule = rules[key]
		ids = sorted(i for name, info in ammo.items() if name in ammo_items and fires(key, rule, name, info)
			for i in ammo_items[name])
		fired_ids.update(ids)
		if origin is not None:
			diag.inherited.append((item["id"], item["name"], item["version"], origin))
		weapons.append({
			"id": item["id"], "name": item["name"], "version": item["version"],
			"firesAmmo": rule[0] != "NOTHING", "ammoIds": ids, "rule": rule[2],
			"source": sources_by_weapon[key]})
	for item in equipment_items:
		if (item["slot"] == "AMMO" and item["id"] not in fired_ids
			and (item["bonuses"]["rangedStr"] or item["offensive"]["ranged"])):
			diag.unfired_ammo.append((item["id"], item["name"], item["version"]))
	return sorted(weapons, key=lambda w: w["id"]), diag


def report_lines(weapons, diag):
	def item(i, n, v):
		return "%d %s%s" % (i, n, " (%s)" % v if v else "")
	out = ["", "## Ammunition (ammo.json)", "",
		"- Bows and crossbows with an ammunition rule: %d (%d fire nothing: charges or built-in ammunition)"
		% (len(weapons), sum(1 for w in weapons if not w["firesAmmo"])),
		"- Rules inherited from the stat canonical: %d" % len(diag.inherited)]
	out += ["  - %s <- %d" % (item(i, n, v), c) for i, n, v, c in diag.inherited]
	out.append("- Bows and crossbows without a rule (ammo unknown; the optimiser does not offer them): %d"
		% len(diag.unknown_weapons))
	out += ["  - " + item(*w) for w in diag.unknown_weapons]
	out.append("- Weapon ammo cells not parsed and not curated: %d" % len(diag.unparsed_weapon_cells))
	out += ["  - %s: %s" % w for w in diag.unparsed_weapon_cells]
	out.append("- Weapon ammo links not resolved and not curated: %d" % len(diag.unresolved_links))
	out += ["  - %s: %s" % w for w in diag.unresolved_links]
	out.append("- Wiki ammunition with no equipment record: %d (%s)"
		% (len(diag.ammo_without_items), ", ".join(diag.ammo_without_items)))
	out.append("- Ammo-slot items with ranged stats that no weapon fires (never picked): %d" % len(diag.unfired_ammo))
	out += ["  - " + item(*a) for a in diag.unfired_ammo]
	return out
