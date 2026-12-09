"""Cross-check cache master weights and amounts against the wiki's per-master assignment tables.

The cache is authoritative (it is what the game reads); a mismatch here is reported, not applied.
"""

import re

from . import normalise
from .sources import load_wikitext

MASTER_PAGES = {
	"TURAEL": "Turael/Slayer assignments", "SPRIA": "Spria", "MAZCHNA": "Mazchna/Slayer assignments",
	"VANNAKA": "Vannaka", "CHAELDAR": "Chaeldar", "KONAR": "Konar quo Maten", "NIEVE": "Nieve/Slayer assignments",
	"DURADEL": "Duradel/Slayer assignments", "KRYSTILIA": "Krystilia", "MORTIMER": "Mortimer",
}
_WEIGHT = re.compile(r"\{\{\+=\|weight\|(\d+)")
_LINK = re.compile(r"\[\[([^\]|]+)(?:\|([^\]]+))?\]\]")
# An amount cell is "130-200" or a fixed "50", optionally behind a data-sort-value attribute.
_AMOUNT = re.compile(r"^\|(?:[^|\n]*\|)?\s*(\d+)\s*(?:[-–]\s*(\d+))?\s*$", re.MULTILINE)
# The wiki tables call the boss task "Bosses" / "Wilderness boss"; the cache calls it "Boss".
_NAME_ALIASES = {"bosses": "Boss", "wilderness boss": "Boss"}


class Checks:
	def __init__(self):
		self.fetched_at = []
		self.compared = 0
		self.mismatches = []
		self.unmatched_rows = []
		self.missing_on_wiki = []


def parse_assignments(wikitext):
	"""Yield (task display name, (min, max) or None, weight) for each table row with a weight."""
	for row in re.split(r"\n\|-", wikitext):
		weight = _WEIGHT.search(row)
		link = _LINK.search(row)
		if not weight or not link:
			continue
		name = normalise.clean_text(link.group(2) or link.group(1).split("/")[-1])
		name = _NAME_ALIASES.get(name.lower(), name)
		amount = _AMOUNT.search(row[link.end():])
		if amount:
			low = int(amount.group(1))
			amount = (low, int(amount.group(2)) if amount.group(2) else low)
		yield name, amount, int(weight.group(1))


def run(fetcher, task_map):
	checks = Checks()
	by_master = {}
	for task in task_map.values():
		for entry in task["masters"]:
			by_master.setdefault(entry["master"], {})[normalise.task_name_key(task["name"])] = (task, entry)
	for master, page in sorted(MASTER_PAGES.items()):
		wikitext, fetched_at = load_wikitext(fetcher, page)
		checks.fetched_at.append(fetched_at)
		seen = set()
		for name, amount, weight in parse_assignments(wikitext):
			match = by_master.get(master, {}).get(normalise.task_name_key(name))
			if match is None:
				checks.unmatched_rows.append((master, name))
				continue
			task, entry = match
			seen.add(task["name"])
			checks.compared += 1
			cache_amount = (entry["min"], entry["max"])
			# Boss amounts are -1 in the cache (the player picks the number), so only weights compare.
			comparable = amount is not None and entry["min"] is not None
			if weight != entry["weight"] or (comparable and amount != cache_amount):
				checks.mismatches.append((master, task["name"], (cache_amount, entry["weight"]), (amount, weight)))
		for task, entry in by_master.get(master, {}).values():
			if task["name"] not in seen:
				checks.missing_on_wiki.append((master, task["name"]))
	return checks
