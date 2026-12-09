# Bundled data schemas

Written 2026-12-08 from the sources verified in `data-sources.md` and `wiki-api.md`. All files live in `src/main/resources/com/slayercompanion/data/`. Later steps may add fields; renaming or removing one needs a Decisions-log entry.

Conventions (all files):
- JSON, UTF-8, keys `camelCase`, stable sort order (by id, then name), no trailing data.
- **Unknown is explicit.** A field whose value could not be sourced is `null` and, where the reader needs to know *why*, listed in the file's `unknowns` array or carried as a tri-state string `"yes" | "no" | "unknown"`. Absence of a key is never used to mean "no".
- Every curated record has `source` (wiki URL, or `"cache:<release>"`), and overrides carry `reason`.
- Ids are game ids (NPC, item, task) as integers.
- Top-level shape: `{ "schemaVersion": 1, "<records>": [...] }`.

## Shared types

`Requirement` (used by locations, travel, task info, equipment overrides) — a discriminated object:
```
{ "type": "skill",   "skill": "ATTACK", "level": 70, "boostable": false }
{ "type": "quest",   "quest": "Priest in Peril", "state": "FINISHED" }      // RuneLite Quest enum name stored too: "questId": "PRIEST_IN_PERIL"
{ "type": "diary",   "region": "KARAMJA", "tier": "HARD" }
{ "type": "item",    "itemIds": [11864, 11865], "quantity": 1 }              // any of
{ "type": "unlock",  "varbit": "SLAYER_UNLOCK_GARGOYLES_HELP", "value": 1 }  // named gameval constant, resolved at load
{ "type": "slayerUnlock", "unlockRow": 6408, "name": "Seeing Red", "gameval": "slayer_rewards_unlock_reddragons" }
                     // a SlayerUnlock (DB table 117) row; how its bit maps to a varbit is resolved (added step 03)
{ "type": "spellbook","book": "ANCIENT" }
{ "type": "combat",  "level": 85 }
{ "type": "members" }
{ "type": "anyOf",   "of": [Requirement, ...] }
{ "type": "unknown", "note": "..." }
```
Skill names are RuneLite `Skill` enum names. Evaluation returns met / unmet(reason) / unknown.

`AttackStyle` enum (normalised): `STAB, SLASH, CRUSH, MELEE` (melee, unspecified type), `RANGED, MAGIC, DRAGONFIRE, TYPELESS, OTHER`. Raw strings are kept alongside.

## `monsters.json` (generated)
Source: calc JSON (stats), wiki Bucket `infobox_monster` (rest), joined on NPC id.
```
{ "schemaVersion": 1, "monsters": [ {
  "key": "abyssal-demon#catacombs-of-kourend",   // stable: page slug + version slug
  "name": "Abyssal demon", "version": "Catacombs of Kourend",
  "npcIds": [7241],
  "combatLevel": 124, "size": 1, "attackSpeed": 4,
  "skills": { "hp":150, "atk":97, "str":67, "def":135, "magic":1, "ranged":1 },
  "offensive": { "atk":0, "str":0, "ranged":0, "rangedStr":0, "magic":0, "magicStr":0 },
  "defensive": { "stab":20, "slash":20, "crush":20, "magic":0, "light":20, "standard":20, "heavy":20, "flatArmour":0 },
  "attributes": ["demon"],                       // calc JSON vocabulary
  "weakness": null | { "element": "FIRE|WATER|EARTH|AIR", "percent": 30 },
  "attackStyles": ["STAB"], "attackStylesRaw": ["Stab"],
  "maxHit": "8",                                  // string: may be "66 (Melee)"; parsed per-style later
  "poison": "NONE|POISON|VENOM|DISEASE|UNKNOWN", "poisonRaw": "No" | null,   // null on 7 monsters (wiki has no value; poison UNKNOWN)
  "slayerLevel": 85 | null, "slayerXp": 150.0 | null,   // null = the wiki states none (usually no requirement); task level comes from tasks.json
  "cannonImmune": "yes|no|unknown",
  "burnImmunity": null | "WEAK|NORMAL|STRONG",
  "taskIds": [42],                                // NPC param 50 + wiki slayer_category + curated pages; bosses include 98
  "source": "https://oldschool.runescape.wiki/w/Abyssal_demon#Catacombs_of_Kourend"
} ], "unknowns": [ { "key": "...", "field": "poison" } ] }
```
Filter: only monsters whose `taskIds` is non-empty (superiors and bosses that count are included). Monster versions the wiki lists but the DPS calculator has no stats for are not bundled; `tools/datagen/report.md` lists them. `version` is `null` for single-version monsters.

## `tasks.json` (generated + `data/curated/task-overrides.json`)
Source: cache DB tables 113/114/115 + `SlayerTaskSublist`, NPC param 50; wiki for gaps.
```
{ "schemaVersion": 1, "tasks": [ {
  "id": 42,                                       // SlayerTask.COL_ID == VarPlayerID.SLAYER_TARGET value
  "name": "Abyssal Demons",                       // COL_NAME_UPPERCASE
  "bossSublistId": null,                          // for boss sub-tasks (task 98): SLAYER_TARGET_BOSSID value
  "isBoss": false,
  "slayerLevel": 85, "combatLevel": 85,          // cache: no requirement = 1 / 0
  "otherRequirements": [Requirement],             // other assignment stat requirements (skill / anyOf)
  "extension": null | { "unlock": Requirement, "min": 200, "max": 250, "additive": false },  // per task in the cache, not per master
  "masters": [ { "master": "DURADEL", "weight": 12, "min": 130 | null, "max": 200 | null,   // null: player picks (boss task)
                 "unlock": null | Requirement, "konarAreaIds": [1, 9], "modifiers": [ { "modifier": "Slayer Quantity Change", "min": 50, "max": 100 } ] } ],
  "monsterKeys": ["abyssal-demon#standard", "abyssal-demon#catacombs-of-kourend", "greater-abyssal-demon", "abyssal-sire#..."],
  "representative": "abyssal-demon#catacombs-of-kourend",
  "source": "cache:2026-12-01-rev243 dbrow 6255 (slayer_target_abyssaldemons)"
} ],
  "konarAreas": [ { "id": 47, "name": "Isle of Souls", "text": "on the Isle of Souls", "requirements": [Requirement], "source": "cache:..." } ],
  "masters": [ { "id": 5, "name": "DURADEL", "display": "Duradel", "sharesListOf": null, "source": "..." },
               { "id": null, "name": "KURADAL", "display": "Kuradal", "sharesListOf": "DURADEL", "source": "<wiki URL>" } ] }
```
Master enum: TURAEL, SPRIA, MAZCHNA, VANNAKA, CHAELDAR, KONAR, NIEVE, STEVE, DURADEL, KURADAL, KRYSTILIA, MORTIMER. `id` is `SlayerMasterTask.COL_MASTER_ID`, which matches `VarbitID.SLAYER_MASTER` (core: Krystilia 7, Mortimer 10). Steve and Kuradal have no cache rows and share Nieve's / Duradel's lists (wiki-confirmed). Boss sub-tasks (`isBoss`) have `masters: []`; the masters' weights for "Boss" live on the generic task `id 98, bossSublistId null`, which has no monsters. Every task id in the cache is present (130 ids: 1–131 except 82, which no task row has), including ones no master assigns directly (legacy metal-dragon ids, Jad/Zuk, …) so any varp value can be explained.

## `equipment.json` (generated + curated effects/overrides) — final shape
Sources: calc `equipment.json` + `equipment_aliases.json` (stats, variants), cache item params 434-437 and the
item's wiki page text (requirements), wiki Quest bucket (quest names), `data/curated/equipment-*.json`.
```
{ "schemaVersion": 1, "items": [ {
  "id": 4151, "name": "Abyssal whip", "version": "",          // calc version ("Charged", "Broken", "50", ...)
  "slot": "WEAPON",                               // HEAD CAPE NECK AMMO WEAPON BODY SHIELD LEGS HANDS FEET RING
  "offensive": { "stab":0, "slash":82, "crush":0, "magic":0, "ranged":0 },
  "defensive": { "stab":0, "slash":0, "crush":0, "magic":0, "ranged":0 },
  "bonuses": { "str":82, "rangedStr":0, "magicDmg":0.0, "prayer":0 },   // magicDmg in percent (occult 5.0)
  "speed": 4, "weaponCategory": "WHIP" | null, "twoHanded": false,      // category keys = weapon-styles.json
  "requirements": [Requirement] | "unknown",      // skill (boostable false), quest, combat, diary, unknown(note)
  "requirementsSource": "cache+wiki",             // cache | wiki | cache+wiki | none | conflict | override |
                                                  // inherited:<id>, each optionally +wikiquest / +override
  "requirementCandidates": null | { "cache": [Requirement], "wiki": [Requirement] },  // only when "unknown"
  "effects": ["SLAYER_HELM_I", ...],              // ids defined in dps-formulas.md §10
  "canonicalId": 4151,                            // stat-identical base item: the calc alias root, or the item itself
                                                  // when its calc stats differ from the root
  "source": "https://oldschool.runescape.wiki/w/Abyssal_whip"
} ],
  "variants": { "<variantId>": <canonicalId> } }  // calc aliases + cache same-name same-stats ids
```
- `requirements: []` means no source states a requirement (cache params absent, page text states none).
  `"unknown"` means the sources conflict and no override settles it; the optimiser treats it as
  "needs confirmation". Quest requirements store the wiki page name in `quest`; `questId` is the
  RuneLite `Quest` constant spelling, but the plugin resolves by `Quest#getName()` first.
- Versions such as `Uncharged`, `Broken`, `Inactive`, `Empty`, `Locked` are separate items with their own ids;
  effect tags are only on versions whose effect works (e.g. `Arclight` `Charged`).
- `variants` covers ids that are not calc records, and also lists calc alias records themselves (848 entries, each equal to that record's `canonicalId`; step 05 checks this at load). Look up an exact record first, then `variants` (`GameData#equipment`); noted, placeholder and worn ids are canonicalised at runtime
  by `ItemManager#canonicalize`. RuneLite's `ItemVariationMapping` is **not** used for stats: 185 of its groups
  mix items with different calc stats.

## `weapon-styles.json` (generated from the wiki's Module:CombatStyles)
```
{ "schemaVersion": 1, "source": "https://oldschool.runescape.wiki/w/Module:CombatStyles", "notes": "...",
  "categories": { "WHIP": { "name": "Whip", "combat": "MELEE",    // MELEE RANGED MAGIC MULTIPLE NONE
    "styles": [ { "name": "Flick", "attackType": "SLASH",          // STAB SLASH CRUSH RANGED MAGIC NONE
      "rangedType": null,                                          // STANDARD LIGHT HEAVY for ranged
      "stance": "ACCURATE",                                        // ACCURATE AGGRESSIVE CONTROLLED DEFENSIVE RAPID
                                                                   // LONGRANGE AUTOCAST DEFENSIVE_AUTOCAST *_FUSE NONE
      "experience": ["ATTACK", "HITPOINTS"], "boost": { "ATTACK": 3 }, "boostRaw": "+3 Attack",
      "description": null } ] } } }
```
Powered staves' accurate style is "+2 Magic" in the module (the +9 base of the magic formula); see ambiguity A1.

## `spells.json` (generated from calc + wiki infobox_spell, curated `data/curated/spell-rules.json`)
```
{ "schemaVersion": 1, "spells": [ { "name": "Fire Surge", "spellbook": "STANDARD",   // STANDARD ANCIENT ARCEUUS
  "baseMaxHit": 24 | null, "maxHitFormula": null | "MAGIC_DART",  // null base: scales with Magic (formula id)
  "element": "FIRE" | null, "magicLevel": 95, "slayerLevel": null | 55,
  "runes": [ { "itemId": 556, "name": "Air rune", "qty": 7 } ],
  "requiredWeaponIds": [],                          // any of; e.g. Iban Blast, god spells, Magic Dart
  "requirements": [Requirement],                    // quest unlocks; unknown(note) for Mage Arena casts
  "multiTarget": false, "targetAttribute": null | "demon",
  "sources": ["calc:<sha>", "<wiki spell page>", "<rule source>"] } ] }
```
Only spells that deal damage are included (calc max hit > 0, plus Magic Dart).

## `ammo.json` (generated from wiki Bow / Crossbow (weapon) / Arrows / Ammunition, curated `data/curated/ammo-rules.json`) — step 10
```
{ "schemaVersion": 1, "weapons": [ { "id": 861, "name": "Magic shortbow", "version": "",
  "firesAmmo": true,                     // false: uses charges / makes its own ammunition (crystal bow, Craw's bow)
  "ammoIds": [882, 883, ...],            // ammo-slot items it fires (all versions: poisoned, seeking)
  "rule": "Up to [[amethyst arrows]]",   // the wiki's wording, or "curated: <reason>"
  "source": "https://oldschool.runescape.wiki/w/Bow" } ] }
```
Every BOW and CROSSBOW item the tables (or their stat canonical) name; the rest are left out = ammunition unknown
(33 today: historical/Gauntlet crystal bows, Training shortbow, Nature's recurve, King's barrage, Silvthrill ballista,
Dark bow (Deadman)). Rule: ammunition exclusive to named weapons ("Only able to be fired by …", ogre/brutal arrows)
goes only to them; otherwise "Up to X" = same kind with level ≤ X's level (the Ammunition page: the level "is
equivalent to the weapon requirement to use that ammunition"). Ammunition the tables omit (fire arrows, unenchanted
gem bolts, tars, Castle Wars ammunition) is fired by nothing and listed in `report.md`.

## `runes.json` (generated from wiki Combination runes / Elemental staves, curated `data/curated/rune-sources.json`) — step 10
```
{ "schemaVersion": 1,
  "combinationRunes": [ { "id": 4697, "name": "Smoke rune", "counts": [554, 556], "source": "<wiki>" } ],
  "itemSources": [ { "itemId": 1387, "name": "Staff of fire", "version": "", "provides": [554],  // rune ids, unlimited
    "source": "<wiki>" } ] }
```
`provides` may name a combination rune (lava battlestaff → lava rune); the loader expands it into the runes it counts
as. Rune ids come from spells.json, else the only unnoted (tradeable, if several) cache item of that name.

## `locations.json` (generated from curated files + wiki task pages) — final shape
Inputs: `data/curated/locations/<task>.json`, `data/curated/places.json`, `data/curated/travel.json`, and the wiki
"Slayer task/<task>" page's Locations / Location comparison table (parsed by `datagen/wikitable.py`). Validated by
`tools/datagen/locations_lint.py` (also run by `build.py`).
```
{ "schemaVersion": 1, "estimateRule": "<text of datagen/locations.py ESTIMATE_RULE>", "locations": [ {
  "id": "abyssal-demons/catacombs-of-kourend",      // <curated file>/<location slug>
  "taskId": 42, "bossSublistId": null,               // boss sub-task (taskId 98) when set
  "name": "Catacombs of Kourend",
  "konarAreaId": 1 | null,                          // SlayerArea id (tasks.json konarAreas), curated
  "monsterKeys": ["abyssal-demon#catacombs-of-kourend"],  // curated, must be monsters of the task
  "spawnCount": 13 | null,                          // first number of the table's Amount cell
  "multiCombat": "yes|no|unknown", "cannon": "yes|no|unknown", "safespot": "yes|no|unknown",  // table {{Yes}}/{{No}}
  "goodForBursting": "yes|no|unknown",              // curated "yes" with a quoted burstingNote; "no" when single-combat
  "wilderness": false, "taskOnly": false,           // curated from the page notes
  "requirements": [Requirement],                    // access, with requirementsSource in the curated file
  "travel": [ { "methodId": "xerics-talisman-heart", "walkTiles": 5, "walkSeconds": 2.7, "transitions": 1,
                "walkComplete": false, "surfaceComplete": true } ],
  "source": "<task page URL, or the curated tableSource>", "routesSource": "<page the routes come from>" | null,
  "points": [ { "x": 1669, "y": 10054, "plane": 0 } ],   // step 16b: Shortest Path targets, see below
  "pointsFrom": "monsters" | "entrance" | null, "pointsSource": "<URL(s), space-separated>" | null
} ] }
```
Curated location file: `{ "schemaVersion": 1, "taskId": 42, "bossSublistId"?: 16 (boss sub-tasks only, files
`boss-<boss>.json`; the generic boss task 98 has no locations), "page": "Slayer task/Abyssal demons" | null, "locations": [
{ "id", "row": "<exact first cell of the table row>" | "table": {plane, pins, amount, multiCombat, cannon, safespot}
+ "tableSource", "name", "monsterKeys", "konarAreaId"?, "wilderness"?, "taskOnly"?, "goodForBursting"? + "burstingNote",
"requirements"? + "requirementsSource", "routes": [ { "methodId", "path": [placeId...], "then": "walk"|"enter",
"transitions": n, "enterAt"?: placeId } ], "routesSource" } ] }` (+ optional `*Note` fields for reviewers, e.g.
`rowNote` when the page has two rows with the same label — the parser matches the first). A route starts at the
method's arrival, walks through the `path` places, then either walks to the nearest monster pin (`walk`, same
coordinate space, plane changes counted as transitions) or enters a dungeon whose interior has no wiki coordinates
(`enter`). `enterAt` (only with `walk`) names a wiki-mapped point just inside a dungeon: the step from the last
`path` place to it is a transition (no tiles), and the walk continues from it to the monster pins (Fremennik Slayer
Dungeon via fairy ring AJR). Rows of the page's table that no curated
location names are listed in `report.md` ("not curated yet"). `"flags"?: {"multiCombat"|"cannon"|"safespot":
{"value": "yes"|"no", "source": <wiki URL>, "quote": "..."}}` fills a flag the table leaves `unknown` with a
fact stated in page text; the lint rejects it where the table states the flag.

`points`: the table row's `{{Map}}` pins, each with its own template's `plane` (a row may map several floors
with one template each), or a curated `table`'s pins with its plane → `pointsFrom` "monsters", `pointsSource` the
location's `source`. Without pins: the last place of each route's `path` that has coordinates (deduplicated) →
"entrance", sourced from those places. Neither → `[]`, null, null. Coordinates are game tiles as the wiki maps give
them (also for `mapID` dungeon maps); never estimated. Coverage is in `report.md`.

`places.json` (curated): `{ "places": [ { "id", "name", "x", "y", "plane" (all null when no wiki map gives the
point), "source", "sourceNote"? } ] }` — dungeon entrances and similar points.

## `travel.json` (generated from `data/curated/travel.json`) — final shape
```
{ "schemaVersion": 1, "estimateRule": "...", "methods": [ { "id": "fairy-ring-cks", "name": "Fairy ring CKS",
  "kind": "SPELL|ITEM|TRANSPORT|WALK",              // TRANSPORT = fairy ring from a house fairy ring (two teleports);
                                                    // WALK = "Walk from <place>": no teleport, arrival =
                                                    // the start point; ranks after every teleport route
  "destination": "Canifis, south of the Slayer Tower",
  "arrival": { "x": 3447, "y": 3470, "plane": 0 } | null,   // wiki map on the source page
  "castSeconds": 6.0,                               // estimate: 5 ticks per teleport (rule in estimateRule)
  "requirements": [Requirement],                    // items (with "name"), runes, levels, quests, diaries,
                                                    // spellbook, assumption
  "source": "https://oldschool.runescape.wiki/w/Fairy_ring" } ] }
```
Times are estimates (labelled `~` in UI). New `Requirement` types:
`{ "type": "runes", "runes": [ { "itemId": 563, "name": "Law rune", "qty": 2 } ] }` (one cast; combination runes,
rune pouch and owned rune-providing staves count) and `{ "type": "assumption", "assumption": "HOUSE_FAIRY_RING" }`
(config; Java enum `data.requirement.Assumption`). `item` requirements may carry a display `"name"`.

## `task-info.json` (generated from curated `data/curated/task-info.json`)
```
{ "schemaVersion": 1,
  "supplies": [ { "id": "antipoison"|"antivenom"|"poison-immunity"|"cannon-base"|"cannon-stand"|"cannon-barrels"
                  |"cannon-furnace"|"cannonballs"|"cannon-quest"|"prayer-restore",
                  "label": "...", "reason": "...", "itemIds": [int], "requirements": [Requirement], "source": url } ],
  "tasks": [ { "taskId": 41, "bossSublistId": null, "name": "Aberrant Spectres", "source": url,
    "items": [ { "id": "nose-peg", "role": "PROTECTION"|"FINISHING"|"ACCESS"|"WEAPON"|"RECOMMENDED",
                 "label": "...", "reason": "...",
                 "wornItemIds": [int],       // equipment ids only; a gear constraint when owned
                 "carriedItemIds": [int],    // for PROTECTION: sufficient without wearing anything
                 "quantity": "1 per kill"|null, "monsterKeys": [key],   // [] = all the task's monsters
                 "exemptBy": Requirement|null, "autoUnlock": slayerUnlock Requirement|null, "source": url } ],
    "notes": [ { "text": "...", "source": url } ] } ] }
```
The curated input names items with selectors (`{"name"}` / `{"namePattern"}`) instead of ids; see
`tools/datagen/README.md` "Task info". Java canonicalises equipment ids to their stat record when loading.

## `data-version.json` (generated)
`{ "schemaVersion": 1, "sources": { "dpsCalcCommit": "<sha>", "cacheRelease": "2026-12-01-rev243", "wikiFetchedAt": "..." }, "counts": { "monsters": n, "tasks": n, "items": n } }`
No `generatedAt`: a wall-clock stamp would make every regeneration differ; `wikiFetchedAt` (latest cached wiki response) dates the data instead.
