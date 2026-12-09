"""Pinned upstream sources and the loaders that turn them into plain Python data.

Pins are bumped by hand (see tools/datagen/README.md) so that a regeneration only changes when we
decide it should.
"""

import io
import json
import os
import re
import tarfile
import urllib.parse

DPS_CALC_COMMIT = "880ab3f324ebea2644681d835448ab9d45c04f5c"  # 2026-11-11, "[automated] Update JSON files"
DPS_CALC_BASE = "https://raw.githubusercontent.com/weirdgloop/osrs-dps-calc/" + DPS_CALC_COMMIT + "/cdn/json/"
DPS_CALC_MONSTERS_URL = DPS_CALC_BASE + "monsters.json"
DPS_CALC_EQUIPMENT_URL = DPS_CALC_BASE + "equipment.json"
DPS_CALC_ALIASES_URL = DPS_CALC_BASE + "equipment_aliases.json"
DPS_CALC_SPELLS_URL = DPS_CALC_BASE + "spells.json"

CACHE_RELEASE = "2026-12-01-rev243"
CACHE_DUMP_URL = (
	"https://github.com/abextm/osrs-cache/releases/download/" + CACHE_RELEASE + "/dump-" + CACHE_RELEASE + ".tar.gz")

WIKI_API = "https://oldschool.runescape.wiki/api.php"
WIKI_PAGE = "https://oldschool.runescape.wiki/w/"

# DB tables (net.runelite.api.gameval.DBTableID): SlayerTask, SlayerMasterTask, SlayerArea,
# SlayerTaskSublist, SlayerUnlock, SlayerModifiers. See docs/research/slayer-task-detection.md.
SLAYER_TABLES = (113, 114, 115, 116, 117, 131)
# gamevals/9 holds dbrow names, gamevals/10 holds dbtable names and column names.
GAMEVAL_DBROW = "9"
GAMEVAL_DBTABLE = "10"
# NPC param holding the slayer task id (SlayerTask.COL_ID) the NPC counts for.
NPC_PARAM_TASK = "50"

# Item params kept from the cache: equipment stats (see equipment.STAT_PARAMS) and the equip
# requirement pairs 434/436, 435/437, plus 438/439 to prove they stay unused.
ITEM_PARAMS = ("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "14", "299",
	"434", "435", "436", "437", "438", "439")

SPELL_FIELDS = ("page_name", "spellbook", "json")

MONSTER_FIELDS = (
	"page_name", "version_anchor", "default_version", "id", "poisonous", "slayer_category", "attack_style", "slayer_level",
	"slayer_experience", "cannon_immune", "max_hit")


def wiki_url(page, anchor=None):
	url = WIKI_PAGE + urllib.parse.quote(page.replace(" ", "_"), safe="/()',!:")
	if anchor:
		url += "#" + urllib.parse.quote(anchor.replace(" ", "_"), safe="()',!:")
	return url


def bucket_query_url(bucket="infobox_monster", fields=MONSTER_FIELDS):
	selected = ",".join("'" + f + "'" for f in fields)
	query = "bucket('" + bucket + "').select(" + selected + ").limit(5000).offset(0).run()"
	return WIKI_API + "?" + urllib.parse.urlencode({"action": "bucket", "format": "json", "query": query})


def wikitext_url(page):
	return WIKI_API + "?" + urllib.parse.urlencode(
		{"action": "parse", "page": page, "prop": "wikitext", "format": "json", "formatversion": "2"})


def load_dps_monsters(fetcher):
	data, _ = fetcher.fetch_json(DPS_CALC_MONSTERS_URL)
	return data


def _load_bucket(fetcher, url):
	data, meta = fetcher.fetch_json(url)
	if "error" in data:
		raise RuntimeError("wiki bucket query failed: " + str(data["error"]))
	rows = data["bucket"]
	if len(rows) >= 5000:
		raise RuntimeError("bucket query hit its 5000-row limit; add paging")
	return rows, meta["fetchedAt"]


def load_wiki_monsters(fetcher):
	return _load_bucket(fetcher, bucket_query_url())


def load_wiki_spells(fetcher):
	return _load_bucket(fetcher, bucket_query_url("infobox_spell", SPELL_FIELDS))


def load_wiki_quests(fetcher):
	"""Page names of every quest (and miniquest) page in the wiki's Quest bucket."""
	rows, fetched_at = _load_bucket(fetcher, bucket_query_url("quest", ("page_name", "official_length")))
	return sorted({r["page_name"] for r in rows}), fetched_at


def load_dps_equipment(fetcher):
	"""(equipment records, aliases {variant id str: canonical id}, spells)."""
	equipment, _ = fetcher.fetch_json(DPS_CALC_EQUIPMENT_URL)
	aliases, _ = fetcher.fetch_json(DPS_CALC_ALIASES_URL)
	spells, _ = fetcher.fetch_json(DPS_CALC_SPELLS_URL)
	return equipment, aliases, spells


def load_wikitext(fetcher, page):
	data, meta = fetcher.fetch_json(wikitext_url(page))
	if "error" in data:
		raise RuntimeError("wiki parse failed for " + page + ": " + str(data["error"]))
	return data["parse"]["wikitext"], meta["fetchedAt"]


_MEMBER = re.compile(r"^dump/(dbrow|npc_defs|gamevals/(\d+))/(\d+)(\.json)?$")


def load_cache(fetcher, cache_dir):
	"""Extract only what we need from the cache dump into one small JSON file, once per release."""
	extract_path = os.path.join(cache_dir, "cache-dump-" + CACHE_RELEASE + ".json")
	if os.path.exists(extract_path):
		with open(extract_path, "r", encoding="utf-8") as f:
			return json.load(f)
	tar_path = fetcher.cached_path(CACHE_DUMP_URL)
	rows, npcs, row_names, table_columns = {}, {}, {}, {}
	with tarfile.open(tar_path, "r:gz") as tar:
		for member in tar:
			m = _MEMBER.match(member.name)
			if not m or not member.isfile():
				continue
			kind, gameval_type, ident = m.group(1), m.group(2), m.group(3)
			if gameval_type not in (None, GAMEVAL_DBROW, GAMEVAL_DBTABLE):
				continue
			record = json.load(io.TextIOWrapper(tar.extractfile(member), encoding="utf-8"))
			if kind == "dbrow":
				if record.get("tableId") in SLAYER_TABLES:
					rows[ident] = {"id": record["id"], "table": record["tableId"], "values": record["columnValues"]}
			elif kind == "npc_defs":
				params = record.get("params") or {}
				if NPC_PARAM_TASK in params:
					npcs[ident] = {"name": record.get("name"), "task": params[NPC_PARAM_TASK]}
			elif gameval_type == GAMEVAL_DBROW:
				row_names[ident] = record["name"]
			elif int(ident) in SLAYER_TABLES:
				table_columns[ident] = {"name": record["name"], "columns": record["files"]}
	slayer_row_names = {k: v for k, v in row_names.items() if k in rows}
	extract = {"release": CACHE_RELEASE, "rows": rows, "npcs": npcs, "rowNames": slayer_row_names,
		"tables": table_columns}
	with open(extract_path, "w", encoding="utf-8") as f:
		json.dump(extract, f, sort_keys=True)
	return extract


_ITEM_MEMBER = re.compile(r"^dump/item_defs/(\d+)\.json$")


def load_cache_items(fetcher, cache_dir):
	"""Item names, equip slot, note/placeholder flags and the params we use, extracted once per release."""
	extract_path = os.path.join(cache_dir, "cache-items-" + CACHE_RELEASE + ".json")
	if os.path.exists(extract_path):
		with open(extract_path, "r", encoding="utf-8") as f:
			return {int(k): v for k, v in json.load(f).items()}
	tar_path = fetcher.cached_path(CACHE_DUMP_URL)
	items = {}
	with tarfile.open(tar_path, "r:gz") as tar:
		for member in tar:
			m = _ITEM_MEMBER.match(member.name)
			if not m or not member.isfile():
				continue
			record = json.load(io.TextIOWrapper(tar.extractfile(member), encoding="utf-8"))
			params = {k: v for k, v in (record.get("params") or {}).items() if k in ITEM_PARAMS}
			items[int(m.group(1))] = {
				"name": record.get("name"), "wearPos1": record.get("wearPos1", -1),
				"noted": record.get("notedTemplate", -1) != -1,
				"placeholder": record.get("placeholderTemplateId", -1) != -1,
				"tradeable": bool(record.get("tradeable")), "geTradeable": bool(record.get("geTradeable")),
				"params": params}
	with open(extract_path, "w", encoding="utf-8") as f:
		json.dump(items, f, sort_keys=True)
	return items


WIKI_BATCH = 50  # titles per revisions query (the API's limit for non-bot clients)


def wiki_pages_url(titles):
	return WIKI_API + "?" + urllib.parse.urlencode({
		"action": "query", "prop": "revisions", "rvprop": "content", "rvslots": "main", "redirects": "1",
		"format": "json", "formatversion": "2", "titles": "|".join(titles)})


def load_wiki_pages(fetcher, titles):
	"""Wikitext of many pages, following redirects, 50 per request.

	Returns ({requested title: wikitext or None if missing}, latest fetch time).
	"""
	out, fetched = {}, []
	titles = sorted(set(titles))
	for start in range(0, len(titles), WIKI_BATCH):
		batch = titles[start:start + WIKI_BATCH]
		data, meta = fetcher.fetch_json(wiki_pages_url(batch))
		fetched.append(meta["fetchedAt"])
		query = data.get("query", {})
		alias = {}
		for step in ("normalized", "redirects"):
			for pair in query.get(step, []):
				alias[pair["from"]] = pair["to"]
		texts = {}
		for page in query.get("pages", []):
			if page.get("missing") or "revisions" not in page:
				continue
			texts[page["title"]] = page["revisions"][0]["slots"]["main"]["content"]
		for title in batch:
			target, seen = title, set()
			while target in alias and target not in seen:
				seen.add(target)
				target = alias[target]
			out[title] = texts.get(target)
	return out, max(fetched) if fetched else None
