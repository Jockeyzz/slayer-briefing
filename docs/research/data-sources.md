# Data sources: monsters, equipment, slayer tasks

Checked 2026-12-08. Raw downloads are cached under `tools/datagen/.cache/research/` (gitignored); trimmed samples are in `docs/research/samples/`.

## 1. Wiki DPS calculator JSON (`weirdgloop/osrs-dps-calc`)

**What it is:** data files published with the calculator. We use the data only, never its code (GPL-3.0).

| File | URL | Size (2026-12-08) | Records |
|---|---|---|---|
| monsters | `https://raw.githubusercontent.com/weirdgloop/osrs-dps-calc/main/cdn/json/monsters.json` | 2,414,798 B | 2,927 (one per monster *version*) |
| equipment | `https://raw.githubusercontent.com/weirdgloop/osrs-dps-calc/main/cdn/json/equipment.json` | 2,846,717 B | 5,100 |
| spells | `.../cdn/json/spells.json` | 8,292 B | spell name, max hit, spellbook, element |
| equipment aliases | `.../cdn/json/equipment_aliases.json` | 14,749 B | variant id → base id (not examined in detail; step 04) |

How checked: `curl` of the URLs above, field census with Python; directory listing via `gh api repos/weirdgloop/osrs-dps-calc/contents/cdn/json`.

**Update cadence:** `gh api repos/weirdgloop/osrs-dps-calc/commits?path=cdn/json/monsters.json` shows "[automated] Update JSON files" commits roughly every 1–4 weeks (2026-08-08, 08-23, 09-01, 09-02, 10-24, 11-11) plus manual regenerations. Record the commit SHA we pull in `data-version.json`.

### Monster fields (every record has all of these)
`id` (one NPC id; other ids of the same version are **not** listed), `name`, `version` (e.g. "Catacombs of Kourend"), `image`, `level`, `speed` (ticks), `style` (list of free-text strings or null), `size`, `max_hit` (**string**, e.g. `"8"`, `"66 (Melee)"`), `skills{atk,def,hp,magic,ranged,str}`, `offensive{atk,magic,magic_str,ranged,ranged_str,str}`, `defensive{stab,slash,crush,magic,light,standard,heavy,flat_armour}`, `attributes` (list: undead, demon, spectral, dragon, fiery, vampyre1/2/3, kalphite, golem, flying, xerician, rat, penance, leafy, shade), `immunities{burn}`, `is_slayer_monster` (bool), `weakness` (`null` or `{element: fire|earth|air|water|none, severity: int %}` — 1,247 monsters have one).

Sample: `samples/dpscalc-monster-abyssal-demon.json`.

`style` is messy free text (65 distinct values: "Crush", "Magical melee", "Dragonfire", "Typeless|Typeless Stab", "Magic (100% prayer penetration)", stray control characters …). The generator must normalise to {melee-stab/slash/crush, ranged, magic, dragonfire, typeless, other} and keep the raw string.

### Equipment fields
`id`, `name`, `version`, `slot` (head, cape, neck, ammo, weapon, body, shield, legs, hands, feet, ring), `image`, `speed` (ticks, weapons), `category` (weapon category: "Whip", "Stab Sword", "Powered Staff", "Powered Book", …; empty for non-weapons), `bonuses{str,ranged_str,magic_str,prayer}`, `offensive{stab,slash,crush,magic,ranged}`, `defensive{stab,slash,crush,magic,ranged}`, `isTwoHanded`, `weight`.

Sample: `samples/dpscalc-equipment-whip-slayerhelm-i.json`.

### Missing from the calculator JSON (need other sources)
| Needed | In calc JSON? | Source found |
|---|---|---|
| Poisonous / venomous attacks | no | wiki Bucket `infobox_monster.poisonous` |
| Slayer category (which task a monster counts for) | no (only `is_slayer_monster`) | **game cache** NPC param 50 = slayer task id; wiki `slayer_category` as cross-check |
| Assigned-by masters, amounts, weights | no | **game cache** DB table 114 `SlayerMasterTask`; wiki master pages as cross-check |
| Slayer level to damage | no | wiki `infobox_monster.slayer_level` |
| All NPC ids of a version | partly (one id) | wiki `infobox_monster.id` (repeated) |
| Cannon immunity | no | wiki `infobox_monster.cannon_immune` |
| Equip requirements | no | **game cache** item params 434–437 (+ curated overrides) |
| Locations | no | wiki "Slayer task/<task>" page Locations table (wikitext) → curated |
| Attack-style detail | free text only | wiki `infobox_monster.attack_style` (also free text) |

## 2. Game cache dump (`abextm/osrs-cache`)

**What it is:** decoded OSRS cache published as GitHub releases. Release used: `2026-12-01-rev243`, asset `dump-2026-12-01-rev243.tar.gz` (35,217,512 B). Contains `item_defs/`, `npc_defs/`, `dbtable/`, `dbrow/`, `param_defs/`, `enums/`, `structs/`, `var_bits/`… as JSON. How checked: `gh api repos/abextm/osrs-cache/releases`, download, `tar`, Python. Sample: `samples/cache-dump-slayer-and-params.json`.

Findings:

- **Slayer tasks: DB table 113** (= RuneLite `DBTableID.SlayerTask.ID`). 131 rows. Column 0 `COL_ID` is the task id (e.g. 42), col 9/10 lower/upper-case name ("abyssal demons" / "Abyssal Demons"), col 1 min combat, col 2 stat requirement pairs, col 15 extension (row, min, max). Row 6255 = Abyssal Demons, task id 42.
- **Master → task: DB table 114** (`SlayerMasterTask`): `COL_MASTER_ID`, `COL_TASK` (dbrow of table 113), `COL_WEIGHT`, `COL_MIN_AMOUNT`, `COL_MAX_AMOUNT`, `COL_AREAS`, `COL_TASK_UNLOCK`. 361 rows. Master ids are numeric; mapping id → master name must be established (cross-check weights against wiki master pages, e.g. Duradel abyssal demons weight 12, 130–200).
- **Konar areas: DB table 115** (`SlayerArea`): area id, text ("on the Isle of Souls"), helper name, hint. 56 rows.
- **NPC → task: NPC param 50.** Abyssal demon ids 415, 7241, 11239 all have `params["50"] = 42`. 2,258 NPC defs carry param 50, covering 119 of 131 task ids. Includes superiors and bosses (Abyssal Sire, Greater abyssal demon) — so the tasks file can list "counts for this task" authoritatively. **Limitation:** one value per NPC, so NPCs counting for two tasks (Brine rats/Rats, Araxytes/Spiders, metal dragons) show only one; 13 tasks have no NPC with param 50 (Araxytes, Boss, Brine Rats, Brutal Black Dragons, Fever Spiders, Metal Dragons, Sulphur Lizards, Temple Spiders, Thermonuclear Smoke Devil, TzKal-Zuk, TzTok-Jad, Undead Druids, Venators). Those come from wiki `slayer_category` + curated overrides. (Table `SlayerTaskSublist` exists in gameval and may explain this — step 03 checks.)
- **Equip requirements: item params 434/435 (`STAT` type: skill index) with 436/437 (level).** Abyssal whip 434=0 (Attack) 436=70; Ahrim's staff 434=6 (Magic), 435=0 (Attack), 436=70, 437=70; Dragon hunter crossbow 434=4 (Ranged) 436=70 — all agree with the wiki pages' prose ("requires 70 Ranged", changed from 65 on 11 May 2022). Param names are not in the dump; meaning inferred from type + these three cross-checks. Skill index order is RuneLite's `Skill` order (0 Attack, 4 Ranged, 6 Magic — consistent with the checks). Params 438/439 likely a third pair; check.
  **Gap:** Slayer helmet (11864) has **no** requirement params although the wiki says it "requires 10 Defence to equip" — some requirements are enforced by scripts. Quest requirements are not params either. So: cache params + `data/curated/equipment-requirements-overrides.json` (with wiki URLs) for known gaps, and unknown requirements stored as unknown.
- Licensing: the cache is Jagex data, the same data RuneLite itself reads at runtime; we redistribute only small derived facts (ids, levels). Noted for step 18 review.

## 3. OSRS Wiki Bucket / pages
See `wiki-api.md` for queries. Wiki content is CC BY-NC-SA 3.0 — attribute in README.

## Decision for the generator
- Stats/bonuses/weakness/attributes: calc JSON (best-maintained combat data, already normalised to ints).
- Poison, slayer level, ids per version, cannon immunity, assigned-by cross-check: wiki Bucket `infobox_monster`, joined on NPC id.
- Task definitions, master weights/amounts, Konar areas, NPC→task: game cache DB tables 113/114/115 and NPC param 50, pinned to a dated `abextm/osrs-cache` release; wiki for gaps.
- Equip requirements: cache item params, curated overrides.
- Locations: curated, seeded from wiki task-page Locations tables.
