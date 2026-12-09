# Manual in-client test

About 20 minutes in the dev client. You log in yourself; nothing here needs your password typed anywhere but the
Jagex launcher / login screen. Write the result of each item (✅ / ❌ + a few words) in the **Results** table at the
end, or report which numbers failed and what you saw.

Facts to compare against: the OSRS Wiki page of your task's monster (attack styles, poison, weakness) and the game
itself (task name and count from your slayer gem / helm "Check").

## Before you start

1. `./gradlew run` from the project folder. The dev client opens; RuneLite's developer tools are on.
2. Optional, for items 22–25: install **Shortest Path** from the Plugin Hub (wrench → Plugin Hub → search
   "Shortest Path") and enable it.
3. In the plugin list (wrench icon → search "Slayer Briefing") the plugin is on.

## A. Before logging in (2 min)

| # | Do | Expected |
|---|----|----------|
| 1 | Click the clipboard icon in the sidebar. | Panel opens: "Not logged in", a "Show overlay" box at the top, a footer with the data version and the OSRS Wiki (CC BY-NC-SA 3.0) attribution. No overlay box on the login screen. |
| 2 | Wrench → Slayer Briefing. | Five sections in this order: Overlay, Account, Combat assumptions, Gear, Travel. Dropdowns read "None", "Super combat potion", "Piety", …. |

## B. First login, bank and task (6 min)

| # | Do | Expected |
|---|----|----------|
| 3 | Log in. **Do not open the bank yet.** | Panel shows your task (or "No slayer task"). If this profile's bank was never seen: an orange "Open your bank once" card at the top of the panel and, with a task, a last overlay line "Open your bank once". |
| 4 | Compare the overlay's first line with your slayer gem's "Check". | Same task name; same remaining count. Master shown in the panel header is the master you got it from. |
| 5 | Open the bank, then close it. | Within a tick the bank hint disappears from panel and overlay; panel footer "Bank scanned" shows today's date and time. The weapon line may change to something from your bank. |
| 6 | Read the overlay line by line (top-left, small box). | 1: task + count. 2: location + "~Ns" travel estimate (a trailing "+" means walking inside the dungeon is not counted; "?" means not estimated). 3: route (teleport). "Attacks …" with an icon per style and a poison/venom heart at the right when it poisons. "Weak …" with the element on the right. Gold "Use <weapon> · <style>". Nothing overlaps or is cut mid-word except with "…". |
| 7 | Open the monster's wiki page. | Attack styles, poison yes/no and elemental weakness on the overlay/panel match the wiki infobox. No line says which prayer to use (by design: Jagex's rules). |
| 8 | Panel: header, Threat, Weakness, Recommended gear. | Header "Combat N   Slayer req. N   Assigned N" (monster's combat level, level the task needs, amount you were given). Gear tab marked "Best" is selected; the gear grid shows items you own (hover a slot: name and why it was picked). Click another style tab: its loadout shows. |
| 9 | Panel: Bring, Location. | "Bring" lists task items (with "Required, not owned" in red when missing), runes for a recommended spell, food. Location: name, route, area flags (multi/cannon/safespot), notes, "Out of reach (N)" → "show" lists other places with the reason. |
| 10 | Kill one task monster. | Count drops by one on overlay and panel within a tick; nothing else flickers or changes. |
| 11 | Hop to another world. | Same task and count come back after the hop; no "Open your bank once" again. |

## C. Config (4 min)

| # | Do | Expected |
|---|----|----------|
| 12 | Overlay section: switch off each line switch one at a time, then back on. | That line disappears/returns at once. The red "missing item / no loadout" line stays even with the weapon line off. |
| 13 | Panel: untick "Show overlay". | Overlay box disappears; the config's "Show overlay" is unticked too. Tick it again: box returns. |
| 14 | Combat assumptions: "Melee potion" → Super combat potion. | Within a moment the panel's melee DPS rises; a line "DPS assumes Super combat." appears under the gear. |
| 15 | Account: Ironman mode → On (on a normal account; or Off on an ironman). | On: no cannon, burst or barrage anywhere in panel or overlay. Set it back to Auto afterwards. |
| 16 | Gear: type the name of your recommended weapon into "Never suggest". | The advice switches to your next-best weapon. Clear the field afterwards. |
| 17 | Gear: untick "Use banked items". | Gear only from what you carry and wear. Tick again afterwards. |

## D. Relog and task end (4 min)

| # | Do | Expected |
|---|----|----------|
| 18 | Log out. | Overlay disappears; panel says "Not logged in". |
| 19 | Close the client completely; `./gradlew run` again; log in. | Panel and overlay come back with the task; "Bank scanned" shows the earlier time (not "never"), no bank prompt. |
| 20 | Finish the task (or skip/cancel it at a master). | Overlay disappears; panel "No slayer task". |
| 21 | Get a new task. | Panel and overlay fill in without relogging; the gear tab is on the new task's best style. |

## E. Shortest Path (optional, 3 min — needs the Shortest Path plugin)

| # | Do | Expected |
|---|----|----------|
| 22 | Panel → Location → "Show path". | Shortest Path draws a path to the nearest spot of the location the panel shows (not "Destination could not be reached"). If a required light source/rope is only in your bank, the path goes via a bank first. |
| 22b | Location → "Other places (N)" → "Path here" under one of them. | The path now leads to that place instead. Each place listed there has its own button (a place with no mapped spot has none). |
| 23 | Set your own Shortest Path destination (right-click world map → set target), then log out. | Your own path stays: Slayer Briefing clears only a path it set itself. |
| 24 | Config → Travel → "Path on new task" on; get a new task. | A path is drawn once; killing monsters does not redraw it. Finishing the task clears it. |
| 25 | With Shortest Path disabled, or Config → Travel → "Shortest Path button" off. | "Show path" is not shown or does nothing; no errors. |

## F. Optional checks the tests could not do (only if you happen to be there)

| # | Check | Report |
|---|-------|-------------|
| 26 | Task from **Steve** or **Kuradal**. | Whether the panel header names the master (it shows nothing if the game reports an unknown master id). Developer tools → Var inspector: the value of varbit `SLAYER_MASTER`. |
| 27 | A Konar task in the **Slayer Tower**: kill in the basement. | Whether kills there count for Konar (the plugin assumes the tower floors only). |
| 28 | Karamja diary with only some tiers done. | Var inspector: values of `ATJUN_EASY_DONE`, `ATJUN_MED_DONE`, `ATJUN_HARD_DONE` (the plugin expects 2 = done). |
| 29 | Hold an uncharged item (e.g. uncharged trident, empty blowpipe). | Whether the game lets you wield and attack with it (the plugin never suggests these). |
| 30 | Arrive by Lassar, Ghorrock, Lumbridge, Draynor Manor or Kourend Castle teleport, or Rada's blessing. | Whether the overlay's "~Ns" looks roughly right for the walk you then make (estimates, not measured). |
| 31 | A task whose place is next to a town (e.g. dwarves, cows, goblins) without owning a teleport there. | The route reads "Walk from <town>" and the panel says "Start" instead of "Arrive"; a teleport you own to another spot ranks above it. |
| 32 | A **Krystilia** task, or a **Konar** task in any area. | The location shown is in the Wilderness (Krystilia) or in Konar's named area. Wyrms/Trolls on Wyrmscraig: whether Konar's "Wyrmscraig" counts kills in Wyrmscraig Cavern too. |
| 33 | Black dragons from Krystilia. | Whether kills in the King Black Dragon Lair count (the task page says the lair is not part of the Wilderness; the plugin marks it Wilderness). |

## Results

2026-12-09: the developer ran every item possible with one current task and reported "Everything seems to work"
(items 1–19, 22, 22b, 23, 25). Items needing a new task (20, 21, 24) and the optional 26–33 are for the plugin's
first real user.

Date: 2026-12-09  Client: RuneLite dev (`./gradlew run`)  Account type: not recorded  Task tested: the account's current task (not named)

| # | ✅ / ❌ | Notes |
|---|--------|-------|
| 1 | ✅ | 2026-12-09, user: everything seems to work |
| 2 | ✅ | 2026-12-09, user: everything seems to work |
| 3 | ✅ | 2026-12-09, user: everything seems to work |
| 4 | ✅ | 2026-12-09, user: everything seems to work |
| 5 | ✅ | 2026-12-09, user: everything seems to work |
| 6 | ✅ | 2026-12-09, user: everything seems to work |
| 7 | ✅ | 2026-12-09, user: everything seems to work |
| 8 | ✅ | 2026-12-09, user: everything seems to work |
| 9 | ✅ | 2026-12-09, user: everything seems to work |
| 10 | ✅ | 2026-12-09, user: everything seems to work |
| 11 | ✅ | 2026-12-09, user: everything seems to work |
| 12 | ✅ | 2026-12-09, user: everything seems to work |
| 13 | ✅ | 2026-12-09, user: everything seems to work |
| 14 | ✅ | 2026-12-09, user: everything seems to work |
| 15 | ✅ | 2026-12-09, user: everything seems to work |
| 16 | ✅ | 2026-12-09, user: everything seems to work |
| 17 | ✅ | 2026-12-09, user: everything seems to work |
| 18 | ✅ | 2026-12-09, user: everything seems to work |
| 19 | ✅ | 2026-12-09, user: everything seems to work |
| 20 | – | needs a new task; for the plugin's first real user |
| 21 | – | needs a new task; for the plugin's first real user |
| 22 | ✅ (2026-12-09) | was ❌ 2026-12-08: "Destination could not be reached". Fixed part 3 (pins off the game map / wrong floor); re-test passed |
| 22b | ✅ | 2026-12-09 |
| 23 | ✅ | 2026-12-09 |
| 24 | – | needs a new task; for the plugin's first real user |
| 25 | ✅ | 2026-12-09 |
| 26–33 | – | optional; for the plugin's first real user |
