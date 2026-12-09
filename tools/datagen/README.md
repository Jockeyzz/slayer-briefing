# tools/datagen — bundled game data generator

Generates the JSON the plugin ships in `src/main/resources/com/slayercompanion/data/`. The plugin
never calls the network at runtime; everything it knows comes from these files. Python 3, standard
library only.

```bash
python3 tools/datagen/build.py                 # use cached responses, fetch only what is missing
python3 tools/datagen/build.py --offline       # cache only; fails if anything is missing
python3 tools/datagen/build.py --refresh-wiki  # re-fetch wiki responses (pinned sources never change)
cd tools/datagen && python3 -m unittest        # normalisation, fetcher, task/monster join tests
```

Generated files are never hand-edited. To change the data, change a source pin,
a normalisation rule, or `data/curated/task-overrides.json`, then regenerate and commit the result
together with `tools/datagen/report.md`.

## Outputs

| File | What | Schema |
|---|---|---|
| `monsters.json` | every monster version that counts for a slayer task: combat stats, styles, poison, weakness, task ids | `docs/research/data-schema.md` |
| `tasks.json` | every task id the game can report (incl. boss sub-tasks), masters with weights/amounts/unlocks, Konar areas, masters list | same |
| `equipment.json` | every calc equipment record: stats, slot, speed, weapon category, two-handed, equip requirements (+ source), effect tags, canonical id; `variants` map | same |
| `weapon-styles.json` | attack styles per weapon category (attack type, stance, xp, invisible boost) | same |
| `spells.json` | damaging combat spells: base max hit, element, levels, rune ids, required weapons, quest unlocks, AoE | same |
| `ammo.json` | ammunition each bow/crossbow fires | same |
| `runes.json` | combination runes; staves/tomes that provide unlimited runes | same |
| `locations.json` | per curated task: locations (table facts + curated flags, Konar area, requirements) and routes with walk estimates | same |
| `travel.json` | teleports/transports: arrival, estimated cast time, requirements | same |
| `task-info.json` | per holdable task: required/recommended items (worn/carried ids), exemptions, auto-use slayer rewards, tips; supply groups (antipoison, cannon parts, ...) | same |
| `data-version.json` | source pins and fetch time, record counts | same |
| `tools/datagen/report.md` | counts, gaps, unknown-field counts, join diagnostics, wiki cross-check | regenerated each run |

Output is deterministic: sorted keys and records, fixed formatting. Two runs on the same cache are
byte-identical; a run from an empty cache differs only in `wikiFetchedAt`.

## Sources

| Source | Pin (in `datagen/sources.py`) | Used for |
|---|---|---|
| `weirdgloop/osrs-dps-calc` `cdn/json/monsters.json` (data only; the code is GPL and never used) | commit `DPS_CALC_COMMIT` | combat stats, bonuses, attributes, weakness, styles, max hit, burn immunity |
| `abextm/osrs-cache` release tarball | `CACHE_RELEASE` | DB tables 113–117 and 131 (tasks, master assignments, Konar areas, boss sublist, unlocks, Mortimer modifiers), NPC param 50 (task an NPC counts for), dbrow/dbtable gameval names |
| OSRS Wiki Bucket `infobox_monster` (one bulk query) | fetched; cached | NPC ids per version, poison, slayer level/xp, cannon immunity, slayer category, default version |
| OSRS Wiki master pages (wikitext) | fetched; cached | cross-check of weights and amounts only (`report.md`) |
| calc `equipment.json`, `equipment_aliases.json`, `spells.json` | `DPS_CALC_COMMIT` | equipment stats, variant aliases, spell max hits/elements |
| cache `item_defs` | `CACHE_RELEASE` | equip-requirement params 434-437, stat params (cross-check), item names/ids (runes, variants) |
| OSRS Wiki item pages (wikitext, 50 per request) | fetched; cached | equip requirements and quest locks stated in the page text |
| OSRS Wiki Bucket `quest`, `infobox_spell`; `Module:CombatStyles` | fetched; cached | quest page names; spell levels and rune costs; weapon styles |
| OSRS Wiki `Bow`, `Crossbow (weapon)`, `Arrows`, `Ammunition`, `Combination runes`, `Elemental staves` (wikitext, one request) | fetched; cached | ammunition compatibility (`datagen/ammo.py`); rune substitutes (`datagen/runes.py`) |
| `Skretzo/shortest-path` `collision-map.zip` and `transports/*.tsv` (BSD-2; collision dumped from the game cache; read only, never bundled) | `collision.SHORTEST_PATH_COMMIT` | which location map pins are game tiles, their real plane, and whether Shortest Path can lead a player there (`datagen/collision.py`, `pointsCheck`) |

To bump a pin: change the constant, run `build.py` (it downloads the new source once), read the
diff of the JSON and `report.md`, and note the bump in the commit message.

## Cache and etiquette

All responses are stored in `tools/datagen/.cache/http/` (gitignored) with the URL and fetch time.
The cache dump is reduced once per release to `tools/datagen/.cache/cache-dump-<release>.json`.
Requests are at least one second apart, retried on 429/5xx with backoff, and sent with the
descriptive User-Agent `SlayerBriefing-datagen/0.1 (...)` (no personal details). A full regeneration
from an empty cache is about 95 requests (one 35 MB tarball from GitHub, four calc JSON files, three
wiki Bucket queries, ten master pages, the CombatStyles module, 76 batched item-page queries), about
two minutes at one request per second.

## Rules worth knowing

- **Monster filter:** a calc monster version is kept if one of its NPC ids has cache param 50, or its
  wiki `slayer_category` names a task (the wiki's "Bosses" category is ignored), or a curated
  override lists its wiki page. Versions the wiki lists but the calc has no stats for are not bundled
  (listed in the report).
- **Master ids** come from the cache row names of `SlayerMasterTask` (`duradel_abyssaldemons` → id 5
  is Duradel); the ids match `VarbitID.SLAYER_MASTER` (core RuneLite names Krystilia = 7 and
  Mortimer = 10, the same as the table). Steve and Kuradal have no rows; they share Nieve's and
  Duradel's lists (curated, sourced).
- **Boss tasks** are `id 98` + `bossSublistId` (the `SLAYER_TARGET_BOSSID` value). Their monsters are
  curated per boss page. The generic task 98 row carries the masters' "Boss" weights.
- **Representative** (default variant for advice): curated if listed; otherwise among monsters named
  like the task, drop unused / Nightmare Zone / one-time quest versions, prefer the wiki page's
  default version, then the lowest combat level, then the first key.
- **Normalisation** lives in `datagen/normalise.py` with tests. Unrecognised values become
  `UNKNOWN` / `OTHER` / `"unknown"`; raw strings are kept next to normalised ones.

## Equipment rules

- **Requirements come from two partial sources.** Cache params 434/435 (skill) + 436/437 (level) are
  on only ~1,000 items and sometimes hold the level to *make* the item (Air battlestaff: Crafting 66);
  438/439 are never set. The item page's own sentences about wielding/wearing it are read by
  `datagen/wikireqs.py` (levels, "Combat" levels, and "completion of [[Quest]]" for pages in the
  wiki's Quest bucket; partial/diary phrasing is skipped and listed for review). `combine` keeps
  agreeing values, prefers the wiki when it states a superset, and marks conflicts `"unknown"`
  with both candidates. Versions without cache params inherit from same-name versions, then from
  the calc alias canonical. `data/curated/equipment-requirements-overrides.json` settles the rest.
  `report.md` records how often the text extractor agrees with the cache.
- **Effects** are tagged only through `data/curated/equipment-effects.json` (selectors by name /
  pattern / version, wiki source per tag, ids defined in `docs/research/dps-formulas.md` §10).
  Untagged items whose names look like an effect family are listed in the report for review.
- **Variants**: calc aliases (resolved to a root) plus equippable cache ids with the same name and
  identical cache stat params as exactly one canonical item. RuneLite's `ItemVariationMapping` is
  too coarse for stats (185 of its groups mix different calc stats) and is not used.
- **Weapon styles** are parsed from the wiki's `Module:CombatStyles` Lua tables (a small table
  parser in `datagen/styles.py`), including the module's Salamander "Flare" display override.

## Ammunition and rune rules

- `datagen/ammo.py` parses the wiki tables; prose cells it cannot read (Dorgeshuun crossbow, ogre bows) and
  ammunition missing from the tables (bone bolts, brutal arrows, enchanted dragon bolts) come from
  `data/curated/ammo-rules.json`, each with a source and reason. Weapons the tables do not name inherit their stat
  canonical's rule or stay unknown (listed in `report.md`).
- `datagen/runes.py` parses the combination-rune and elemental-staff tables; `data/curated/rune-sources.json` adds
  the Kodai wand, twinflame staff and charged tomes with the page sentence quoted.
- `canonicalId` is the calc alias root only when the variant's calc stats equal the root's; otherwise the item is
  its own canonical (broken Barrows pieces "0", trimmed kiteshields). Requirements are still inherited from the root.

## Locations and travel

`datagen/wikitable.py` reads each curated task's wiki "Slayer task/<task>" Locations / Location comparison table
(row label, monster pins of the `{{Map}}` template incl. `x:..,y:..` pins and `plane`, first number of Amount,
`{{Yes}}`/`{{No}}` flags — anything else stays `unknown`). `datagen/locations.py` joins it with the curated files and
computes the walk estimate; `locations_lint.py` validates the curated files (standalone:
`python3 tools/datagen/locations_lint.py`, offline against the cached pages).

Each location also gets `points` (the Shortest Path targets): the row's pins with each `{{Map}}`
template's own plane (`wikitable.map_points`), else the mapped entrances its routes lead to, else none. Coverage and
the locations without points are listed in `report.md`.

### Curation procedure (repeat per task)

1. Fetch the task page through the cached fetcher (`sources.load_wikitext(fetcher, "Slayer task/<Task>")`; follow a
   `#REDIRECT`) and list its table rows. Tasks without a table (e.g. Cave kraken) use the monster or dungeon page
   and give the facts in `"table"` with a `"tableSource"`.
2. Pick rows to curate (all rows eventually; start with those the page recommends). For each: `monsterKeys` from
   the row's Map `name`/`levels` or Amount cell matched to `tasks.json` keys (versions named after the place, or
   NPC ids); `taskOnly` / `wilderness` from the row notes; `goodForBursting: "yes"` only with a quoted
   `burstingNote`; `konarAreaId` when a `tasks.json` Konar area name matches the place.
3. Read the place's own wiki page ("Transportation" section): access requirements (with `requirementsSource`), the
   teleports it names, and the entrance coordinates (a `{{Map}}` pin). Add missing entrances to `places.json`
   (coordinates `null` when no wiki map gives them — never estimated by hand).
4. Add each teleport to `travel.json` from its own page: arrival coordinates from the page's map (teleport
   location tables, fairy ring code table), requirements (item ids from the cache extract, runes, levels, quests,
   spellbook, diaries). Fairy rings need the `HOUSE_FAIRY_RING` assumption plus the page's quest/staff rules.
5. Write routes: `path` = entrance places walked through, `then` = `walk` (monsters on the same map, e.g. Slayer
   Tower floors, with `transitions` = floors climbed) or `enter` (dungeon). When a wiki map gives a point just
   inside the dungeon (e.g. a teleport that lands there), add it as a place and use `walk` with `enterAt` so the
   inside walk is timed. Facts the plugin cannot read (a fairy ring that needs an earlier visit, a teleport
   unlocked at a machine, partial quest progress) are `{"type": "unknown", "note": ...}` requirements: the route
   then shows as uncertain instead of silently assumed.
   Fetching many place/teleport pages: `sources.load_wiki_pages` takes 50 titles per request (cached).
   Boss sub-tasks: one file per boss, `boss-<boss>.json` with `"taskId": 98, "bossSublistId": N`,
   `page: null` and the lair as a `table` from the boss page. Lit light sources: copy the item list in
   `cave-horrors.json` (ids from the Light source page and each item's lit version).
   A place reached on foot from a nearby town (the page names no teleport, or as an extra option) gets a `WALK`
   method "Walk from <town>" (arrival = the town's wiki map point); such routes rank after every teleport.
   A multicombat / cannon / safespot fact stated only in page text (the table says unknown) goes in `flags` with
   its source and a quote.
6. `python3 tools/datagen/build.py --offline` (fetch new pages first without `--offline`), check `report.md`
   "Locations and travel", run `./gradlew test`.

## Task info

`data/curated/task-info.json` is curated by hand and resolved by `datagen/taskinfo.py` into `task-info.json`.

- **Sources.** Regular tasks: the "Required Items" column of
  [Slayer task#List of assignments](https://oldschool.runescape.wiki/w/Slayer_task#List_of_assignments). Boss
  sub-tasks: each boss page (plus Smoke Devil Dungeon for the facemask, Dragonfire for the shields). Every entry,
  item and note carries a wiki `source`. A task with `"items": []` is a statement: the wiki lists no required items.
- **Selectors, not ids.** Items are named `{"name": ...}` or `{"namePattern": ...}` and resolve against the cache item
  definitions (noted/placeholder ids skipped); a selector matching nothing is an error. `worn` options must match at
  least one equipment record and keep only equipment ids (they become gear-optimiser constraints); `carried` keeps
  every cache id.
- **Roles.** `PROTECTION` (worn, or `carried` alone suffices: super antifire), `FINISHING`, `ACCESS`, `WEAPON`
  (informational; `DamageRules` enforces it), `RECOMMENDED` (not mandatory). Optional `monsterKeys` limits an entry to
  some of the task's monsters (baby dragons need no dragonfire protection), `exemptBy` is a requirement that removes
  the need (elite Kourend & Kebos diary for boots of stone), `autoUnlock` a SlayerUnlock gameval resolved from the
  cache (the item is still needed; the reward only uses it automatically, per the unlock's cache description).
- **Not repeated here:** location access items (light sources, ropes, spades for the Mole) are location requirements;
  cannon and bursting suitability come from the locations' wiki table flags.
- **Supplies** are fixed ids the plugin looks up (`Supply` constants in Java); the lint fails if one is missing.
- Lint runs inside `build.py` (coverage of every holdable task, unique slugs, roles, URLs, monster keys, unlocks,
  requirements); `tests/test_taskinfo.py` covers it.

