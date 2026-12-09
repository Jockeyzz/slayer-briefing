# Architecture

This is the target design. Its assumptions are backed by the research notes in `docs/research/`.

## Shape

```
 game client ──► adapters (client thread) ──► immutable snapshots ──► pure core ──► TaskAdvice ──► UI
                 task/  items/  player/        SlayerTask              combat/        (immutable)   ui/overlay
                                               OwnedItems              gear/                        ui/panel
                                               PlayerProfile           location/
 bundled JSON ──► data/ (GameData) ───────────────────────────────────► advice/
```

The **pure core** has no dependency on `net.runelite.api.Client`. Everything it needs arrives as plain immutable values. That is what makes simulated testing possible: tests build snapshots by hand or from fixture files and assert on the resulting `TaskAdvice`.

## Packages (`com.slayercompanion`)

| Package       | Responsibility                                                                                   | Client access |
|---------------|--------------------------------------------------------------------------------------------------|---------------|
| root          | `SlayerCompanionPlugin`, `SlayerCompanionConfig`, wiring, event subscriptions                    | yes           |
| `data`        | JSON models, `GameData` repository (monsters, tasks, equipment, locations, travel, requirements) | no            |
| `task`        | `SlayerTaskTracker` → `SlayerTask` (task id/name, remaining, master, assigned area, boss)        | yes           |
| `items`       | `OwnedItemsTracker` → `OwnedItems`; item canonicalisation; per-profile persistence               | yes           |
| `player`      | `PlayerProfileReader` → `PlayerProfile` (levels, quests, diaries, spellbook, prayers, unlocks)   | yes           |
| `combat`      | `DpsCalculator`, `Loadout`, combat styles, equipment effects                                     | no            |
| `gear`        | `GearOptimizer`: best owned loadout per combat style under constraints                           | no            |
| `requirement` | `RequirementEvaluator`: one evaluator for every data requirement (met / unmet with reason / unknown) | no            |
| `location`    | `LocationAdvisor`: reachable locations ranked by estimated travel time                           | no            |
| `advice`      | `AdviceService` builds `TaskAdvice` from task + profile + owned items + config                   | no            |
| `ui.overlay`  | `TaskOverlay` — renders a `TaskAdvice`                                                           | no (render)   |
| `ui.panel`    | `SlayerCompanionPanel` — renders a `TaskAdvice`                                                  | no            |

## Data

Bundled under `src/main/resources/com/slayercompanion/data/`:

| File                 | Origin                              | Contents                                                                                              |
|----------------------|-------------------------------------|-------------------------------------------------------------------------------------------------------|
| `monsters.json`      | generated                           | per monster variant: ids, name, levels, defensive stats, attributes, elemental weakness, attack styles, max hit, poisonous/venomous, immunities, slayer level |
| `tasks.json`         | generated + curated overrides       | per slayer task: id (game value), name, masters, monster variants that count, default "representative" variant |
| `equipment.json`     | generated                           | per item: id, name, slot, bonuses, speed, weapon category, two-handed, equip requirements, effect tags |
| `spells.json`        | generated + curated                 | combat spells: base max hit, element, spellbook, level, runes                                         |
| `weapon-styles.json` | generated (wiki Module:CombatStyles) | attack styles per weapon category (type, stance)                                                      |
| `ammo.json`          | generated (wiki ammunition tables) + curated | which ammunition each bow/crossbow fires; charge-using bows fire none                 |
| `runes.json`         | generated (wiki) + curated          | combination runes and worn items that provide unlimited runes                                         |
| `locations.json`     | generated from curated (`data/curated/locations/`, `places.json`) + wiki task-page tables | per task: locations, which variants are there, multi/single, cannon allowed, burstable, access requirements, travel options with time estimates |
| `travel.json`        | generated from curated `data/curated/travel.json` | teleport/transport methods and what each needs (items, quests, levels, diaries, spellbook)            |
| `task-info.json`     | generated from curated `data/curated/task-info.json` (wiki Required Items column, boss pages) | per task: protective/finishing/access items (worn and carried options), weapon rules, exemptions, auto-use rewards, recommended extras, tips; supply groups (antipoison, cannon parts) |
| `data-version.json`  | generated                           | generation date, source revisions                                                                     |

Verified sources (see `docs/research/data-sources.md`, `wiki-api.md`, `data-schema.md` for exact fields):

- **Monster and equipment stats:** the JSON published by the OSRS Wiki DPS calculator (`weirdgloop/osrs-dps-calc`, `cdn/json/monsters.json`, `equipment.json`, `spells.json`; automated updates every few weeks). Data only — never its code.
- **Monster facts not in those files** (poisonous/venom, slayer level, all NPC ids per version, cannon immunity, assigned-by cross-check): one bulk OSRS Wiki **Bucket** query on `infobox_monster` (`api.php?action=bucket`). There is no Semantic MediaWiki/`ask`.
- **Slayer tasks** (task ids, names, masters with weights/amounts, Konar areas, boss sub-tasks) and **which NPCs count for a task** (NPC param 50 = task id): the **game cache**, decoded by `abextm/osrs-cache` releases (DB tables 113 `SlayerTask`, 114 `SlayerMasterTask`, 115 `SlayerArea`, `SlayerTaskSublist`). These are the same tables the client reads, so task ids match what the plugin sees at runtime. Wiki master pages / `slayer_category` cover gaps.
- **Equip requirements:** game-cache item params 434–437 combined with the item's wiki page text (the cache covers only ~1,000 items and sometimes stores a making level), quest locks from the page text, plus a curated overrides file (Slayer helmet's 10 Defence, conflicts). Each item records `requirementsSource`; conflicts stay `"unknown"`.
- **Locations:** curated by hand, seeded from each wiki "Slayer task/<task>" page's Locations table (multicombat / cannonable / safespot columns).
- Item and NPC id sanity: RuneLite `gameval` constants and `ItemManager` at runtime.

Every curated entry carries a `source` URL. Unknown values are explicit (`null` / `"unknown"`), never guessed.

## Key behaviours

**Task detection.** Mirror RuneLite's core Slayer plugin (`docs/research/slayer-task-detection.md`), without depending on it: varps `SLAYER_COUNT`, `SLAYER_TARGET`, `SLAYER_AREA`, `SLAYER_COUNT_ORIGINAL` and varbit `SLAYER_TARGET_BOSSID` (task id 98 = boss task) resolved through the game DB tables `SlayerTask` / `SlayerTaskSublist` / `SlayerArea` on the client thread; re-read on `VarbitChanged` for those ids (deferred with `invokeLater`) and on plugin start while logged in. Master from varbit `SLAYER_MASTER`. Konar tasks carry an assigned area, which pins the location. The core `Task` enum is package-private and matches by NPC name, so our own task → monster mapping comes from bundled data.

**Owned items.** The bank is only readable while it is open, so bank contents are captured on `ItemContainerChanged` and persisted per RuneScape profile (`ConfigManager#setRSProfileConfiguration`, keyed by account hash + profile type, so leagues/DMM/beta stay separate; reload on `RuneScapeProfileChanged`). Inventory and worn equipment are live. The UI states when the bank snapshot was last taken, and says so plainly if it never was. Item variants (charged, degraded, ornamented, locked) are canonicalised to the stat-bearing item; `ItemManager#canonicalize` handles noted/placeholder ids, our generated variant table handles the rest. Account type comes from varbit `IRONMAN` (the `getAccountType()` API is deprecated).

**DPS.** Standard OSRS max-hit and accuracy formulas for melee, ranged and magic, then task-relevant modifiers (slayer helmet/black mask, salve, elemental weakness, demonbane, dragonbane, leaf-bladed and similar). Assumed boosts and prayers come from config and the player's levels. Output: DPS, max hit, accuracy, attack speed for a `Loadout` against a monster variant.

**Gear optimiser.** Candidates = owned items the player can equip (levels, quests) minus anything excluded by config, items with unknown requirements, versions that may need charging, and ammunition below a minimum quantity (all reported). Per combat style, per weapon, weapon style and spell: items whose effects can matter, required items, fired ammunition and rune-providing shields are enumerated explicitly; every other item only matters through two summed bonuses, so only the Pareto front of those sums is kept (exact, checked against brute force). Task constraints (a mandatory protective item, weapons that can damage the monster at all) are hard constraints. ~30 ms for maxed-main, cancellable, off-thread.

**Location.** For the task (or the Konar-assigned area), keep locations whose access requirements the player meets, estimate each travel option the player can actually use, rank by total estimated time, and report the best with its route (rules in `LocationAdvisor`'s Javadoc). Krystilia's tasks only count Wilderness kills; other tasks suggest Wilderness locations only when the config allows it. When the player enables cannon or bursting (never in ironman mode), suitable locations rank first. Times are estimates from wiki map coordinates (run 2 tiles per 0.6 s tick); dungeon interiors have no coordinates, so most estimates cover the surface only and are labelled so. Requirements the client cannot see come from config assumptions (`houseFairyRing`).

**Shortest Path (optional).** Each location carries map points (monster pins, else mapped entrances;
`locations.json` `points`). `advice.PathTargets` (pure) picks the targets: pins of the REACHABLE locations, else the
UNCERTAIN ones, else the walking fallback, at most 5 spread-out pins per location, with item requirements Shortest
Path can check (carried task items the player owns; location items such as light sources). `TaskAdvice.pathTargets`
holds them. `ShortestPathBridge` (root package, client thread) posts `PluginMessage("shortestpath", "path", …)` when
the panel's button is clicked or, with `shortestPathAuto`, once per new task; it clears a path it drew (task
change/end, logout, plugin stop) only after `getTarget`/`currentTarget` confirms Shortest Path still shows exactly
those targets. No config overrides are sent: the player's Shortest Path settings stay theirs.

**Advice.** `AdviceService` (one per loaded `GameData`) produces one immutable `TaskAdvice`: task header, the monster variant at the chosen location, threat (attack styles, poison/venom, max hit — never a prayer recommendation), weakness (by defence roll; elemental), gear (best style, loadout, DPS, alternatives), location choice (best reachable; else first uncertain with caveats; else a location whose own requirements are not failed but whose routes are all unavailable, with a NO_ROUTE warning), task item statuses, inventory list, tips, warnings. Order: location → monster → task items (owned worn protection becomes a `GearConstraints` requirement) → gear → inventory. Ironman mode (resolved by `IronmanMode`) disables cannon, burst/barrage and multi-target spells everywhere. Recomputed by `AdviceUpdater` when the task, owned items, profile or config change: debounced 50 ms on the executor, newer requests cancel older ones, failures become a quiet "advice unavailable" state logged once.

## UI

See `DESIGN.md`. The overlay shows a handful of lines; everything detailed lives in the side panel.

## Config (group `slayercompanion`)

Settled (keys permanent; pinned by `ConfigLayoutTest`). Sections: **Overlay** (`showOverlay`, five line switches), **Account** (`ironmanMode` AUTO/ON/OFF, `cannon` default on, `bursting` default off — both ignored in ironman mode), **Combat assumptions** (`meleeBoost`, `rangedBoost`, `magicBoost`, `meleePrayers`, `rangedPrayers`, `magicPrayers`: DPS inputs only), **Gear** (`excludedItems` comma-separated names, `useBank`, `minAmmo`, `minCasts`, `unconfirmedRequirements`), **Travel** (`wilderness`, `houseFairyRing`, `shortestPath` button default on, `shortestPathAuto` default off). `AdviceOptionsFactory` maps config + profile to `AdviceOptions` (pure). RS-profile key `bank` holds the bank snapshot.

## Threading

| Work                               | Thread                         |
|------------------------------------|--------------------------------|
| Reading vars, containers, quests   | client thread                  |
| Advice computation / optimiser     | plugin `ScheduledExecutorService` |
| Panel updates                      | EDT (`SwingUtilities.invokeLater`) |
| Overlay render                     | client thread, read-only on a `volatile TaskAdvice` |
| Shortest Path plugin messages      | client thread (`ShortestPathBridge`)  |
