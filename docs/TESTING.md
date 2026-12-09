# Testing strategy

Correctness is established in layers that need no game; the live client is used last, by a person, with a checklist.

## Layers

| # | Layer                    | What it proves                                                                 | How                                                                                           |
|---|--------------------------|--------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------|
| 1 | Unit tests               | Each class does its job                                                        | JUnit + Mockito, as in the RuneLite plugin template                                            |
| 2 | Data validation          | Bundled data is complete and consistent                                        | Tests over the real JSON: schema, ids exist in RuneLite `gameval`, cross-references resolve, every task has ≥1 monster and ≥1 location, every curated entry has a source |
| 3 | Golden DPS tests         | The DPS engine matches the wiki calculator                                     | Expected values produced once by running the wiki's DPS calculator (osrs-dps-calc, used only as a reference, none of its code is included), stored as fixtures with the inputs; tolerance stated in the test |
| 4 | Simulated game state     | Adapters react correctly to game events                                        | Mock `Client`, fire `VarbitChanged`, `ItemContainerChanged`, `GameStateChanged`, etc. into trackers; assert snapshots |
| 5 | Scenario / sweep tests   | End-to-end advice is sane for every task                                       | Player archetype fixtures × every assignable task → `TaskAdvice`; invariants asserted (below) |
| 6 | Render snapshots         | UI looks right                                                                 | Render overlay and panel off-screen to PNG (`./gradlew snapshots` → `build/snapshots/`); the PNGs are reviewed by eye against `DESIGN.md` |
| 7 | In-client check          | It works in the real game                                                      | User runs `./gradlew run`, logs in, follows `docs/MANUAL_TEST.md` (written)        |

## Player archetypes (`src/test/resources/profiles/`)

Fixtures holding levels, completed quests, unlocks and an owned-item list:

- `fresh-ironman` — low levels, almost nothing owned
- `mid-main` — ~base 70s, typical mid-game bank
- `mid-ironman` — similar levels, self-found style gear, no cannon
- `maxed-main` — everything

Use these everywhere rather than inventing ad-hoc inventories per test.

## Sweep invariants (layer 5)

For every archetype × every task assignable to it:

- advice is produced without exception, within the time budget
- the recommended loadout uses only owned, equippable items and satisfies the task's mandatory-item constraints
- the recommended style's DPS is ≥ every alternative shown, and > 0 unless a warning explains why
- a location is given, its requirements are met by the archetype, and its route uses only methods the archetype has
- ironman mode never suggests cannon, burst or barrage
- no field that is rendered is null/empty without a matching "unknown" label

## Spot-check oracle (layer 5)

A hand-written table of ~25 well-known tasks with facts verified on the wiki at writing time (attack styles, poisonous yes/no, weakness, mandatory item). The sweep compares advice to it. Each row carries its wiki URL.

## Rules

- Test at the lowest layer that can catch the bug.
- A golden value is never edited to make a test pass. If engine and oracle disagree, find out which is wrong; record genuine oracle discrepancies in the test with an explanation.
- Tests must not hit the network. Data generation and the oracle run separately and their outputs are committed.
- Snapshot PNGs are reviewed by eye, not pixel-diffed (font rendering differs across machines). Structural assertions (line count, text content, bounds) go in ordinary tests.
- Performance budgets are tests: optimiser under 500 ms for `maxed-main` on any task, and under 2 s for a hoarder's bank (maxed-main + 1,000 random equipment records, `GearPerformanceTest`); overlay `render()` allocation-light and under 1 ms. `SessionProfileTest` writes a session profile (data load, recompute, render, heap) to `build/reports/performance/profile.txt`.

## In-client notes

- `./gradlew run` starts a developer-mode RuneLite with the plugin loaded. The tester logs in themselves; nothing in the project handles credentials.
- Jagex-account logins in a dev client need a one-time setup by the user, described on the RuneLite wiki ("Using Jagex Accounts"). The README links it.
- Developer mode provides a var inspector and widget inspector, useful for confirming task vars against what layer 4 simulates.
