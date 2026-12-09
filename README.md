# Slayer Briefing

A RuneLite plugin for your current slayer task. It tells you where to kill the monster and how to get there, what
the monster attacks with and its weakness, and which items you own to wear and bring.

Information only: the plugin never automates gameplay, sends input or changes menus. It does not say which prayer to
use, because Jagex's third-party client guidelines forbid that.

![Overlay](docs/screenshots/overlay.png)

## What it shows

**Overlay** (top left, Alt-drag to move): task and kills left, the fastest place you can reach and the route there
with a travel estimate, the monster's attack styles and poison or venom, its weakest defence and elemental weakness,
and the weapon and style to use from what you own.

**Side panel** (scroll icon in the sidebar):

- **Threat:** attack styles, max hit and poison.
- **Weakness:** the monster's defence for each attack type.
- **Recommended gear:** the best Melee, Ranged and Magic loadout from your bank, inventory and worn items, with DPS,
  accuracy and max hit.
- **Bring:** task items (for example a nose peg, rock hammer or ice coolers), the teleport for the route, runes,
  potions and antipoison.
- **Location:** route, arrival point, needs, area facts (multicombat, cannon, safespot), other places, and places
  that are out of reach with the reason.

<img src="docs/screenshots/panel.png" alt="Side panel" width="225">

*The renders above come from the plugin's snapshot tests. Item pictures there are lettered placeholders; the client
shows the real item sprites.*

## Getting started

1. Install from the Plugin Hub (search "Slayer Briefing").
2. Log in and **open your bank once**. Until you do, gear advice uses only your inventory and worn items, and the
   plugin says so. The bank is remembered per account (RuneLite profile) and refreshed every time you open it.
3. Get a task. The overlay and panel fill in. Kills update the count right away.

## Settings

| Section | Setting | What it does |
|---|---|---|
| Overlay | Show overlay, Location, Route, Attack styles, Weakness, Weapon | Show or hide the overlay and each of its lines. The panel has a "Show overlay" tick box too. |
| Account | Ironman mode | Auto (from your account type), On or Off. On: no cannon and no bursting or barraging. |
| Account | Use a cannon | When you own every cannon part and cannonballs and have done Dwarf Cannon, places where a cannon is allowed rank first and the parts go in "Bring". |
| Account | Burst or barrage | Lets the gear advice pick Burst/Barrage spells and ranks bursting spots first, when you can cast them. Off by default (it costs runes on every task). |
| Combat assumptions | Melee/Ranged potion, Magic boost, Melee/Ranged/Magic prayer | **Inputs to the DPS numbers only.** Defaults are none. The panel says which assumptions the DPS uses. A chosen potion is added to "Bring" when it boosts the recommended style. |
| Gear | Never suggest | Comma-separated item names the gear advice never uses. |
| Gear | Use banked items | Count your bank (as last seen) as well as what you carry and wear. |
| Gear | Minimum ammo, Minimum casts | Ammo or runes you need before a ranged or spell loadout is offered (default 100 each). |
| Gear | Items with unclear requirements | Also offer items whose wear requirements the wiki and the game cache disagree on. |
| Travel | Wilderness locations | Suggest Wilderness places for tasks that don't need the Wilderness. Krystilia's tasks always use the Wilderness. |
| Travel | House has a fairy ring | Counts your house fairy ring as a travel method. The plugin can't read this from the game. |
| Travel | Shortest Path button, Path on new task | See below. |

### Ironman

With an ironman account (detected automatically, or forced in the settings), the plugin never suggests a cannon or
bursting/barraging. Gear advice always comes from items you own, for every account type.

### Optional: Shortest Path

If you also use the [Shortest Path](https://github.com/Skretzo/shortest-path) plugin by Skretzo (Plugin Hub), the
panel's **Show path** button (and **Path here** under each other place) asks it to draw a path to the spot. The two
plugins talk only through RuneLite's plugin messages, the interface Shortest Path documents for other plugins.
Without Shortest Path the buttons do nothing.

- "Path on new task" (off by default) draws a path whenever you get a new task, replacing one you set yourself.
- A path this plugin drew is cleared when the task ends, on logout and when the plugin stops, but only while Shortest
  Path still shows it. A path you set yourself is never cleared.

## Limitations

- **Travel times are estimates.** They are walking distance between wiki map points plus fixed teleport and transition
  times. Walking inside dungeons is usually not counted ("+" after the time). Some travel is not modelled: canoes,
  magic carpets, Quetzal, spirit trees and gliders, boats/sailing, most of the Wilderness obelisk network.
- **Some unlocks can't be read** (fairy ring CIR/DJR, the digsite pendant's Fossil Island option, partly done quests).
  Places behind them show "?" and the reason.
- **DPS is a calculation, not a simulation.** It covers auto-attacks only: no special attacks, no defence reduction,
  no multi-target burst DPS. Some effects are not modelled, for example enchanted bolt procs, Mark of Darkness, the
  Eclipse atlatl's Strength-based max hit (the atlatl is never suggested), and Vardorvis's falling Defence. The full
  list is in [`UNSUPPORTED.md`](src/main/java/com/slayercompanion/combat/UNSUPPORTED.md).
- **Threat and weakness describe one monster:** the one the advice is for, named in the panel. Other monsters at the
  same place can attack differently, for example the other Dagannoth Kings or the other Barrows brothers.
- **Unknown stays unknown.** When the wiki and the game data don't state something, the plugin shows "unknown" and
  never guesses.
- **Items that need charges** (uncharged, empty or broken versions) are never suggested.
- **Locations:** every task and every master's assignment has at least one place. Some places a task page lists are not
  included yet (see `tools/datagen/report.md`).

## Data and updates

The plugin works offline from data bundled in `src/main/resources/com/slayercompanion/data/`. The data is generated
ahead of time by `tools/datagen/` and is never fetched while you play. The panel footer shows the data version (game
cache release and wiki fetch date).

**After a game update** (new monsters, items or task changes), a maintainer regenerates the data:

1. In `tools/datagen/datagen/sources.py`, set `CACHE_RELEASE` to the new [abextm/osrs-cache](https://github.com/abextm/osrs-cache)
   release and `DPS_CALC_COMMIT` to a newer [osrs-dps-calc](https://github.com/weirdgloop/osrs-dps-calc) commit
   (data files only).
2. Run `python3 tools/datagen/build.py --refresh-wiki`. It fetches about 100 requests at most one per second.
3. Run `./gradlew build`. The data-validation tests flag:
   - item and NPC ids missing from RuneLite's `gameval` constants (update RuneLite in `build.gradle` too);
   - tasks without monsters, or a master assignment without a location the master allows;
   - unknown enum values, missing fields and dangling references (the loader names the file and record);
   - effect tags without an implementation;
   - wiki markup left in player-facing text, and prayer wording.
4. Review the changes in the JSON and in `tools/datagen/report.md` (new gaps, unknown fields, cross-check mismatches),
   then commit both.

The player's task is read from the game's own tables, so a task the bundled data doesn't know shows as "No data for
this task" rather than wrong advice.

## Attribution

- [Old School RuneScape Wiki](https://oldschool.runescape.wiki/): monster facts (poison, slayer level, cannon
  immunity, NPC ids, slayer categories, max hits), equipment requirements stated on item pages, quest names, weapon
  combat styles (Module:CombatStyles), spell levels and rune costs, ammunition compatibility, combination runes and
  rune-providing staves, task locations with their map pins, dungeon entrances and teleports, required items and
  tips. Wiki content is licensed under [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/). Each
  record links to its wiki page in its `source` field.
- [weirdgloop/osrs-dps-calc](https://github.com/weirdgloop/osrs-dps-calc): monster and equipment combat stats,
  equipment variant aliases and spell max hits from its published JSON data. Data only; none of its (GPL) calculator
  code is used. DPS formulas are implemented from the wiki's formula pages.
- The game cache via [abextm/osrs-cache](https://github.com/abextm/osrs-cache): slayer task, master and Konar area
  tables, which NPCs count for a task, item equip-requirement params, item names and ids.
- [Skretzo/shortest-path](https://github.com/Skretzo/shortest-path) (BSD 2-Clause): its collision map and transport
  tables are read at data-generation time to check which map spots a player can reach. Nothing from it is bundled.

## For developers

Requires JDK 11 or newer (developed on JDK 17, compiled with `--release 11`). Use the Gradle wrapper:

```bash
./gradlew build      # compile, all tests, checkstyle
./gradlew run        # RuneLite dev client with the plugin
./gradlew snapshots  # render the overlay and panel to build/snapshots/
```

Logging in to a dev client with a Jagex account needs the one-time setup in RuneLite's wiki:
[Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts). The in-client test
checklist is [`docs/MANUAL_TEST.md`](docs/MANUAL_TEST.md); [`docs/RELEASE.md`](docs/RELEASE.md) covers testing a
build and submitting to the Plugin Hub.

## License

BSD 2-Clause, see [`LICENSE`](LICENSE). `config/checkstyle/checkstyle.xml` is adapted from RuneLite (BSD 2-Clause).
Bundled game data is under the licences in [Attribution](#attribution).
