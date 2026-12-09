# OSRS Wiki API

Checked 2026-12-08. Endpoint: `https://oldschool.runescape.wiki/api.php`. Raw responses cached in `tools/datagen/.cache/research/`.

## What is live
- `action=query&meta=siteinfo&siprop=general|extensions` → MediaWiki **1.45.8**, extensions include **Bucket** and **Scribunto**. No Semantic MediaWiki / Cargo (so no `action=ask`).
- Bucket namespace is 9592. `list=allpages&apnamespace=9592` lists 53 buckets, including `Infobox monster`, `Infobox item`, `Infobox bonuses`, `Infobox npc`, `Infobox location`, `Locline`, `Npc id`, `Item id`, `Quest`, `Recommended equipment`, `Varbit`. **There is no slayer-task bucket.**
- Bucket schema: read page `Bucket:<Name>` (JSON content) via `action=query&prop=revisions&rvprop=content&rvslots=main&titles=Bucket:Infobox_monster`.

## Bucket query syntax (works)
```
GET api.php?action=bucket&format=json&query=<Lua-ish chain>
bucket('infobox_monster')
  .select('page_name','version_anchor','id','poisonous','slayer_level','slayer_category','assigned_by','attack_style','cannon_immune')
  .where('page_name','Abyssal demon')      -- also .where('poisonous','!=','No')
  .limit(5000).offset(0)
  .run()
```
- Selecting an unknown field returns `{"error":"Field immune_to_poison not found in bucket infobox_monster."}`.
- `page_name` is selectable although not in the schema.
- **Bulk:** `limit(5000)` returned all **3,377** monster rows (≈640 KB) in one request; `offset(5000)` returned 0. One request covers the whole monster set.
- Repeated fields come back as JSON arrays (`id`, `slayer_category`, `assigned_by`, `attack_style`, `max_hit`).

Sample: `samples/wiki-bucket-infobox-monster-abyssal-demon.json`.

### `infobox_monster` fields we need
`id` (repeated text NPC ids per version), `version_anchor`, `combat_level`, `poisonous`, `attribute`, `max_hit`, `slayer_level`, `slayer_category`, `assigned_by`, `attack_style`, `attack_speed`, `elemental_weakness`, `elemental_weakness_percent`, `poison_resistance`, `venom_resistance`, `cannon_immune`, `thrall_immune`, `burn_immune`, `freeze_resistance`, plus all stat/bonus fields. Full list in the cached schema.

Value hygiene observed over all 3,377 rows (the generator must normalise and keep unknowns unknown):
- `poisonous`: "No" 2,997; null 155; "Yes" 37; "Yes ([[venom]])" 37; "N/A" 34; "Yes (8)" etc. (damage in parentheses); "[[Disease]] (10)"; "No (only when explodes)"; one-off prose. → map to {none, poison(+start damage if given), venom, disease, unknown}; anything unrecognised = unknown.
- `slayer_category`: 121 distinct values incl. junk ("No", "None", a value with a `UNIQ--ref` marker).
- `assigned_by`: lower-case master names mostly; also "Mortimer", "kuradal", "steve", "konar quo maten", "no", "unknown" → alias table.
- `cannon_immune`: "Not immune" / "Immune" / null.
- `elemental_weakness`: mixed case ("Fire"/"fire"), "None".

### Equipment
- `Bucket:Infobox_bonuses` has stats, slot, speed, range, combat style — **no equip requirements**.
- `Bucket:Infobox_item` has id, members, tradeable, quest, weight — **no equip requirements**.
- Item pages state requirements only in prose ("requires an Attack level of 70 to wield"). → requirements come from the game cache (see `data-sources.md`).

## Slayer tasks and locations (page wikitext)
Fetch with `action=parse&page=<title>&prop=wikitext&format=json&formatversion=2`.
- **`Slayer task`** page: "List of assignments" table: Slayer level, task link, superiors/alternatives, locations, required items (e.g. nose peg / slayer helmet), other requirements (quests, combat), masters. Useful for `task-info.json` required items.
- **Per-master task tables** (amount, extended amount, unlock requirement, alternatives, weight): on `Duradel/Slayer assignments`, `Nieve/Slayer assignments`, `Turael/Slayer assignments`, `Mazchna/Slayer assignments` (transcluded subpages); inline on the master pages `Mortimer`, `Krystilia`, `Konar quo Maten`, `Chaeldar`, `Vannaka`, `Spria`. Column sets differ per master (Konar adds "Possible locations"; Krystilia adds wilderness level). Sample: `samples/wiki-wikitext-duradel-assignments-head.txt`.
- **`Slayer task/<Task>`** pages (209 titles under that prefix, many redirects/aliases): `{{Infobox Slayer}}` with per-master amounts and weights, a "Monster variants" table, and a **"Locations" table** with columns Location, Maplink (coordinates), Amount, Multicombat, Cannonable, Safespottable, Notes. This is the best seed for curated `locations.json`. Sample: `samples/wiki-wikitext-slayer-task-abyssal-demons-locations.txt`.
- Note the masters now include **Mortimer** (wiki: "the second-highest level Slayer master" is Duradel, "after Mortimer"), and Metal dragons is one combined task since 27 Aug 2025. Plan for 12 masters including variants (Steve/Nieve, Kuradal/Duradel).

## Monster locations
`Bucket:Locline` holds only `members, mapid, plane, coordinates, leagueregion` — no location names or task linkage; not useful for us. Use the task pages above.

## Etiquette (from `RuneScape:Real-time_Prices`, the wiki's API guidance page found via search)
- "Please set a descriptive User-Agent!" — "This is the only thing we ask!"; contact info optional. We use `SlayerBriefing-datagen/0.1 (RuneLite plugin data generator; https://github.com/runelite/plugin-hub)` — no personal details.
- No explicit rate limit; they reserve the right to block abusive volume. Our rule stays ≤1 request/second, cache everything under `tools/datagen/.cache/`, prefer one bulk Bucket query over per-page calls.
- Total for a full regeneration: 1 Bucket query for monsters + ~1 page per task (~130) + ~10 master pages ≈ 2–3 minutes at 1 req/s.
