# Plugin Hub rules, Jagex guidelines, and existing slayer plugins

Researched 2026-12-08. Every claim below cites what was fetched in that session. Quotes are kept
under 15 words. "Unconfirmed" marks anything not backed by a fetched source.

Sources fetched:

| Source | How | Version |
|---|---|---|
| runelite/plugin-hub `README.md` | `gh api repos/runelite/plugin-hub/contents/README.md` | master @ `ff3acb9910cbeeb4a3cf28bc7ccdc319f45d738a` |
| plugin-hub `.github/workflows/build.yml`, `LICENSE`, `package/verification-template/README.md` | `gh api` | same |
| Packager source `package/src/main/java/net/runelite/pluginhub/packager/Plugin.java` | `gh api repos/runelite/plugin-hub-tooling/...` | master @ `c9e2fb4fb1d49a860ef68bc6fe34c0dab4f60aa9` (the hub workflow downloads release `v6` of this repo) |
| RuneLite wiki "Rejected or Rolled-Back Features" | `curl https://raw.githubusercontent.com/wiki/runelite/runelite/Rejected-or-Rolled-Back-Features.md` | fetched 2026-12-08 |
| Jagex "Third Party Client Guidelines" | `curl https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1` (not blocked; dated 01 June 2022 on the page) | fetched 2026-12-08 |
| OSRS Wiki `Boss` (redirect target of `Slayer boss`, `Demi-boss`), `Boss Slayer`, `Superior slayer monster` | wiki `action=parse&prop=wikitext` | fetched 2026-12-08 |
| Weird Gloop licensing page | `https://meta.weirdgloop.org/api.php?action=parse&page=Licensing` | fetched 2026-12-08 |
| plugin-hub PRs #17141, #11375, #17158, #17925, #18797, #18893, #19397, #19500, #19768, #19811, #20725, #21328 | `gh pr view` / `gh api .../issues/N/comments` | fetched 2026-12-08 |
| Hub plugin manifests `plugins/*slay*`, `plugins/best-gear-setup` and their repos' README / `runelite-plugin.properties` at the pinned commit | `gh api` | fetched 2026-12-08 |

The example-plugin template's agent guidelines summarise most of this; this file adds sources, the
prayer verdict, limits found in the packager, and the competitor survey.

---

## 1. Submission requirements (plugin-hub README + packager)

### Repository and manifest
- Start from the example-plugin template; the repo **must be public** (README "Creating new plugins", step 2).
- `runelite-plugin.properties` fields: `displayName`, `author`, `description`, `tags`, `plugins`, `version`
  (optional; commit used if missing), `build=standard` (README step 9). The packager fails the build if
  `displayName`, `author`, `description` or `plugins` are empty, and warns about unused keys
  (`Plugin.java` lines ~935–1034).
- Submission = one file `plugins/<internal-name>` in a fork of plugin-hub with `repository=<https clone url ending .git>`
  and `commit=<full 40-char sha>` (README "Submitting a plugin"; packager regexes `REPOSITORY_TEST`, `COMMIT_TEST`).
  Optional keys the packager reads: `authors`, `warning`, `jarSizeLimitMiB` (Plugin.java ~line 298–305).
- The manifest file name (the internal name) must match `^[a-z0-9-]+$` (`PLUGIN_INTERNAL_NAME_TEST`), and a
  `PluginDescriptor.internalName`, if set, "must match the real internal name" (packager error string).
  A hub file named `slayer-briefing` does not exist today (checked the hub tree, 3,529 plugin files). Note
  `slayer-companion` **is taken** (idayley/osrs-slayer-companion), so the plugin is named Slayer Briefing.
- Code may not use the `net.runelite` package: packager error "use of net.runelite package namespace is not allowed".
- `build=standard` replaces your `build.gradle`/`settings.gradle` during the hub build (README "Build type"),
  so anything custom in our `build.gradle` (e.g. a `snapshots` task) only affects local builds.
- CI: the PR runs `.github/workflows/build.yml` on JDK 11 with the packager; there is also a
  "RuneLite Plugin Hub Checks" status that may say "Changes are needed." (README step 8).
- Updates: change `commit=` in the same manifest; keep fixes in a single PR (README "Updating a plugin",
  and reviewer "Do not open new PRs" on #20725).

### Size limits (from packager source)
| Thing | Limit | Source |
|---|---|---|
| Output jar | 10 MiB default (`jarSizeLimitMiB = 10`); build fails above, warns above 80% | `Plugin.java` lines 204, 704–711 |
| Source archive | 10 MiB (`MAX_SRC_SIZE_MIB`); files that would overflow it are skipped | lines 111, 511–513, 753–757 |
| `icon.png` | ≤ 256 KiB; must be a readable image; > 50×100 px area is an error ("It should be 48x72 px") | lines 761–793; README step 10 says "no larger than 48x72 px" |

**Automated-review token limit (bot comment, not in README).** On PR #18797 the `runelite-github-app`
bot said: "Plugins larger than 200k tokens are not eligible for automatic review", and that
"Comments, resources, test sources, and the readme do not count". A maintainer added that manual review
"basically never happens anymore" (riktenx, same PR). So keep `src/main/java` well under ~200k tokens;
bundled JSON resources do not count toward it.

### Bundled data size norms (measured, `src/main/resources` at repo HEAD, 2026-12-08)
| Plugin | Total resources | Largest file |
|---|---|---|
| slay-queen | 0.32 MB | `tasks.json` 0.30 MB |
| slayer-sensei | 0.70 MB | `slayer_areas.json` 0.52 MB |
| slayer-bis | 0.82 MB | `equipment.json` 0.38 MB |
| best-gear-setup | 1.34 MB | `encounter-prayers.json` 0.85 MB |
| slayer-suite | 4.26 MB | `monsters.json` 2.0 MB (+1.6 MB route collision zip) |

All of these are merged hub plugins, so a few MB of JSON is accepted. The hard cap is the 10 MiB jar
(compressed). No rule found about JSON vs gzip; best-gear-setup ships a `.json.gz`.

### Dependencies
Any dependency that is not a transitive dependency of `runelite-client` needs Gradle dependency
verification and manual maintainer checking, which "adds significantly" to review time (README "Third party
dependencies"). Our plan (no new runtime deps) avoids this.

### Licence
- README "Licensing your repository" says to pick `BSD 2-Clause "Simplified"`.
- Reviewer on Slayer Suite (#19397, Psychemaster): the LICENSE "doesn't match our template"; use the
  plugin-hub `LICENSE` with authorship swapped. The same reviewer said a separate data-attribution document
  is the right place for the dataset licence, not the main LICENSE.

### Resources
Load bundled files with `getResourceAsStream`, not `getResource` (README "Plugin resources"): the plugin
is run from a jar, not unpacked.

### Forbidden language features / APIs (Rejected-or-Rolled-Back wiki, "Forbidden language features")
Java only (no Kotlin/Scala). No reflection, JNI/JNA, subprocesses, downloading code; no `Desktop.open`,
`LinkBrowser.open`, `Desktop.browse` (`LinkBrowser.browse` is allowed), `Thread.interrupt`/`Thread.sleep`,
`Client.menuAction` (one exception), `java.io` file APIs (use `Filepath`), `java.lang.Runtime`,
`java.lang.management`, `KeyboardFocusManager`, `Robot`, non-OkHttp network clients; no own `Gson` or
`OkHttp` instances; no `net.runelite` package; no minified/obfuscated code. Rule of thumb quoted on the
page: "if we cannot review every single line of source code ... we will not accept it."
Also new (dated on the page): plugins "as of 10/14/2026" with functionality locked behind paid external
services are prohibited. Not relevant to us.

Interpretation (unconfirmed): these rules apply to code that ships (`src/main`). Snapshot tests under
`src/test` that write PNGs with `ImageIO`/`java.io` are not packaged into the hub jar, but keep them out of
`src/main` regardless.

### Rejected feature categories relevant to us (same wiki page)
- "Plugins that simulate content for any purpose" — do not frame a DPS estimate as a fight simulator; it
  is a calculation, but avoid anything that replays a fight.
- "Any new high-end PvM boss plugins" are not being considered.
- "Plugins that manipulate the core RuneLite UI such as: Overlays or info boxes ..." — we only add our own
  overlay/panel, which is normal; do not touch other overlays or the sidebar frame.
- "Plugins which modify other plugin's configs" — read the core Slayer plugin's state only, never write
  its config.
- Menu: "Conditional menu entry removing" is rejected; we add no menu entries anyway.

---

## 2. Jagex third-party client guidelines

The page lists boss restrictions first. Quote of the scope sentence: "Any features which aid any boss
fights by doing any of the following are prohibited" — followed in parentheses by "(this includes all Raids
sub-bosses, Slayer bosses, Demi-bosses, and wave-based minigames ...)". That boss-scoped list is: next-attack
prediction, projectile target/impact indicators, prayer switching indicators, attack counters, automatic
where-to-stand indicators.

Then a "larger list of specific feature examples which are unacceptable" in a two-column table
(feature / category). Two prayer rows appear there, both in category Combat:

1. "Indicates what prayers to use in what order, for example in the Cerberus boss fight"
2. **"Indicates which prayer to use in any combat situation"**

Row 2 is **not** inside the boss-scoped list. It says "any combat situation".

### KEY QUESTION: does "no combat prayer recommendations" cover ordinary slayer monsters?

**Verdict: yes — it applies to every combat situation, including ordinary slayer monsters, not only bosses.**

Evidence:
- Jagex text (URL: https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1):
  "Indicates which prayer to use in any combat situation" — listed as unacceptable, not boss-scoped.
  (The template guidelines file "No combat prayer recommendations" under the boss list; the Jagex source is broader.)
- Plugin Hub enforcement on a **non-boss** case: PR #17141 *clue-combat-helper* (clue-scroll wizards and
  guards, not bosses), reviewer ldavid432 on 2026-09-29: "Can you remove the recommended prayer aspect",
  quoting the Jagex line. The author removed the prayer line and the PR was merged 2026-09-30.
- PR #20725 *Combat & XP Tracker* (2026-11-16), reviewer rsbfox: offensive prayer prompt must go, citing
  "indicate which prayer to use in any combat situation." So it covers offensive prayers too
  (Piety/Rigour/Augury prompts), not only protection prayers.
- Slayer Suite removed its prayer icons **before** its review: commit `0c9ee10` "Remove prayer guidance: no
  prayer icons, hints or prayer state, per the third-party client guidelines" (2026-10-25); its README now
  says it "does not say which prayer to use". SlayerBIS's README: "never suggests prayers".

Counter-evidence (inconsistent enforcement, do not rely on it):
- *slay-queen* (#17158, merged 2026-09-26) lists "protection prayer" in its PR description.
- *Slayer Sensei* (#17925, merged 2026-10-06) README has "a prayer line" in its fight notes.
- *Best Gear Setup* 1.1.4 (#21328, merged 2026-11-25): "each setup shows the protection prayer to use".
  These got through, but reviewers rejected the same thing twice elsewhere, and "If it is difficult for us
  to ensure the plugin isn't against the rules we will not merge it" (plugin-hub README, "Reviewing").

### What counts as a "slayer boss"
Neither Jagex nor RuneLite define it. The OSRS Wiki `Slayer boss` redirects to `Boss#Slayer bosses`, which
says they are "only unlocked by training Slayer" and each needs a task for the boss or its monster. The
table lists exactly 8: **Shellbane gryphon, Grotesque Guardians, Abyssal Sire, Kraken, Cerberus, Araxxor,
Thermonuclear smoke devil, Alchemical Hydra** (wiki `Boss` page, section "Slayer bosses", fetched
2026-12-08). Separately, **boss tasks** ("Boss Slayer", the *Like a boss* unlock) can assign any of a wide
set of bosses (GWD generals, Wilderness bosses, Barrows, etc., per wiki `Boss Slayer`); those are bosses
under the Jagex rule's "any boss fights". "Demi-boss" has no wiki definition page (it redirects to `Boss`);
the term is used for e.g. Skotizo, Hespori, Revenant maledictus, Chaos Fanatic, Gauntlet demi-bosses
(wiki search snippets). **Superior slayer monsters** are described by the wiki as "more powerful versions
of normal Slayer monsters", not bosses (wiki `Superior slayer monster`).

### What the plugin must suppress
For **all tasks** (regular and boss):
- No "use Protect from X" line, no prayer icons shown as advice, no offensive-prayer suggestion, no
  prayer-switch hints. The overlay therefore has no "which prayer protects" line (`docs/DESIGN.md`).
- DPS maths may still *assume* an offensive prayer internally if it is stated as an assumption, not a
  prompt (unconfirmed — no reviewer statement found either way; safest is a config "assume Piety/Rigour/
  Augury" phrased as an assumption, or assume none).

Likely acceptable (precedent, not a rule): showing the monster's attack style(s) and whether it
poisons/venoms as wiki facts. Slayer Suite, after removing prayer guidance, still shows "attack style,
weakness ... poison" in its hover card and was merged (#19397). Display the style as a fact
("Attacks: melee, magic"), never paired with a prayer name or prayer icon.

For **boss tasks** (the 8 slayer bosses, any *Like a boss* assignment, demi-bosses, wave minigames),
additionally suppress everything on the Jagex boss list: next-attack/phase prediction, projectile or
impact indicators, attack counters, automatic safe-tile hints, mechanic timers, NPC-focus indicators. Our
design has none of these, but the boss advice must be static (location, gear from owned items, travel) —
recommend also hiding per-phase attack-style text for bosses, since multi-style boss attack lists read as
mechanic guidance (judgement call, unconfirmed by any reviewer). "New high-end PvM boss plugins" are not
accepted, so do not grow a boss-specific helper.

---

## 3. CC BY-NC-SA attribution for wiki data

- OSRS Wiki text is CC BY-NC-SA 3.0 for revisions on/after 1 October 2018 (earlier: CC BY-SA 3.0), per the
  Weird Gloop licensing page.
- No Plugin Hub rule about wiki attribution was found in the README or the rejected-features page.
- Reviewer precedent (#19397): keep LICENSE as the plain BSD-2 template; put the data licence in a separate
  document. Slayer Suite's `DATA-ATTRIBUTION.md` names the source wiki, the licence with link, states the
  dataset is a derivative distributed under the same licence, a Jagex trademark note, and a table of
  page → revision id. That is a good model: our `tools/datagen` already records the source URL per entry;
  also record the wiki revision id and retrieval date, and generate the attribution file from it.
- ShareAlike means the bundled JSON resources are CC BY-NC-SA while the Java code stays BSD-2; say so
  explicitly in README and the attribution file.

---

## 4. Existing slayer-related Plugin Hub plugins

Method: all hub manifest files whose name contains `slay` (plus `best-gear-setup`), descriptions from each
repo's `runelite-plugin.properties` at the pinned commit; READMEs skimmed for the advice-type plugins.
Pure trackers (loot, timers, streaks, logs, odds) are grouped at the end. "Prayer" = what the README says
about prayer advice.

### Direct overlap (task advice: gear from owned items and/or location)
| Hub name (repo) | What it does | Prayer advice? | How Slayer Briefing differs |
|---|---|---|---|
| Slayer Suite (pricecheckgg/slayer-suite) | All-in-one: task card, spots ranked for the account with built-in door-to-door routing, bank readiness check, alerts, history, loot | Removed; README: does not say which prayer to use | Ours is a small information overlay + panel; no alerts, routing engine, tracking or attack guard; ironman cost filter |
| Slayer Sensei (rRexhepi/slayer-sensei) | Where to do the task, gear check, fight notes, points/blocks/reward planner | Has "a prayer line" in fight notes | No master/points planning; DPS-ranked gear from owned items; no prayer line |
| SlayerBIS (iiRetroo/slayer-bis) | Highest-DPS gear from bank per style, inventory plan, burst tab, teleports | "never suggests prayers" | Closest on gear; ours adds the minimal in-game overlay with location + attack facts and an ironman/no-cannon/no-burst mode |
| Slayer Best in Bank (FreeArcanes/slayer-best-in-bank) | Task-aware loadouts from owned items with ranking modes (Max DPS, Prayer Sustain, Low Cost) | Prayer only in DPS assumptions/sustain | Simpler; adds location/route and monster facts overlay |
| Slayer Loadout (MikeN3/slayer-loadout) | Best owned gear per style with DPS calc and mechanic notes | Offensive prayer assumed in DPS (config) | Adds location/how to get there and overlay |
| Slay Queen (kitten-lissy/slay-queen) | What to bring from owned gear, required items, cannon rules, burst stacks, loot helpers, bank highlighting | Listed protection prayer in PR | No bank highlighting; location focus; no prayer advice |
| All-In Slayer (danieljglover/AIO-Slayer-Assistant) | Wiki-first trip planner: destination, loadout from owned gear, packing checks, strategy guides | "no live prayer or tile prompts" | Ours derives gear by DPS from wiki stats rather than strategy-guide tables |
| Slayer Codex (Pluckss/SlayerCodexPlugin) | Wiki strategy gear matrices per task with "your best" column | not mentioned | Computed rather than wiki-table gear; overlay with location |
| Slayer Prep Check (billderksen/slayer-prep-check) | Required items + best set from bank following wiki "Recommended equipment" tables; bank tag button | not mentioned | Same as above; plus location |
| Slayer Companion (idayley/osrs-slayer-companion) | Prep (weaknesses, items, best owned gear), where to go ranked by XP/GP/travel, on-task stats | not mentioned | Name taken (why ours is "Slayer Briefing"); ours is offline-only, no profit tracking |
| SlayerPlus (rickernet/SlayerPlus) | Gear + 4x7 inventory from owned items, bank tag, staged travel via Shortest Path, highlights recommended menu text | not mentioned | No menu/inventory highlighting, no travel guidance stages |
| Ultimate Slayer (keeza1993/ultimate-slayer) | Modular sidebar: owned loadout comparisons, supplies/teleport checklist, drop markers | "Plan protection, prayer, food" checklist | Overlay-first; no drop markers |
| SlayerAIO (Kiyogitpy/SlayerAIO) | Categories, locations, combat style recommendations, ETA, GP/hr, skip suggestions | README empty (37 bytes) | No skip/GP advice |
| Best Gear Setup (aknaus1/best-gear-setup) | Best gear for any monster from owned items or budget; trips, overhead advice | Yes, "protection prayer to use" | Task-driven, location + overlay; no prayer advice |
| Slayer Prep Assistant (palle00/Slayer-Prep-Assistant) | Helps prepare gear, inventory and supplies | not mentioned | — |
| Slayer Assistant (LeeOkeefe/slayer-assistant-plugin) | Task search: locations, required items, attack styles, masters, wiki links | none | Automatic for current task; owned-gear optimisation |
| Slayer Helper (adrocic/slayer-helper) | "helpful slayer task information" (README 40 bytes) | unknown | — |
| Slayer Simplified (Wulfic/slayer-simplified) | Task browser, 200+ locations, Shortest Path navigation, loot tables fetched from wiki | none | No runtime wiki fetch; owned-gear optimisation |
| Wilderness Slayer (BrastaSauce/wilderness-slayer) | Best location and info for wilderness tasks | none | All masters |
| Configurable Slayer Task Overlay (NathanVegetable) | Configurable overlay + map locations on new task | none | Gear and monster facts |
| Slayer Item Reminders (MaeveMcT) | Reminds which items to bring | none | Full gear recommendation |
| Slayer Alternatives (Delkyy) | What else counts for the task and xp each gives | none | Complementary |

Names from the brief: Slayer Sensei, Slayer Suite, SlayerBIS, Slayer Loadout, Slayer Best in Bank, Slayer
Codex and slayer-companion all exist (table above).

### Trackers and other slayer utilities (no overlap with our advice)
better-slayer (task odds/sorting), impolite-slayer, slayer-additions, slayer-bank-tab, slayer-block-lists,
slayer-boosting, slayer-cape-reminder, slayer-clog-check, slayer-drop-prioritizer, slayer-history,
slayer-hunter-tracker, slayer-ledger, slayer-loot, slayer-master-cancel-dialogue-block, slayer-scape-target,
slayer-setup-prompt, slayer-streak, slayer-swaps, slayer-tag-highlight, slayer-task-eta, slayer-task-logger,
slayer-task-loot, slayer-task-luck, slayer-task-odds, slayer-task-sorter, slayer-task-speed,
slayer-task-time-tracker, slayer-task-timer, slayer-tracker, slayer-wiki, slayerdex, superior-slayer-event,
superior-slayer-tracker, untrimmed-slayer-cape-helper.

### Positioning takeaway
The space is crowded (20+ advice-type plugins). The plugin-hub README asks authors to prefer contributing to
existing plugins "to avoid fragmentation". Our distinguishing points must be explicit in the README: a
**minimal overlay** combining location + monster facts + best owned attack option, an **ironman/no-cost
mode** (no cannon, no burst/barrage), strict sourcing (every fact from the wiki with "unknown" shown), and
fully offline data. None of the 21 READMEs fetched advertise an ironman cost mode: a keyword search for "iron" hit
only SlayerBIS, and both hits are unrelated (an "environment" word match and a group-ironman shared-storage
setting). Plugins whose README was not fetched (trackers) were not checked.
