# DPS test oracle: running osrs-dps-calc headlessly

Researched 2026-12-08. Result: **headless running works.** No browser fallback is needed.

## What it is

The OSRS Wiki DPS calculator (`weirdgloop/osrs-dps-calc`, **GPL-3.0**) is cloned into a gitignored
cache and *executed* by a tiny driver to produce expected numbers for our Java DPS tests.

- Upstream: https://github.com/weirdgloop/osrs-dps-calc
- Pinned commit: `69eb3b45194c34c35a7f6aa976baea4f9b925ac4` (2026-11-23)
- Clone location: `tools/oracle/.cache/osrs-dps-calc` (ignored by `tools/**/.cache/` in `.gitignore`; ~1.2 GB with `node_modules`)
- Driver: `tools/oracle/driver.js` (ours, BSD-2-Clause, ~100 lines)

## Licensing (read before touching this)

- We **run** their code; we never copy or port it. Nothing from the clone is committed, and no
  upstream source is read into `src/` of the plugin.
- `tools/oracle/driver.js` is a **driver, not a port**: it contains no combat formulas. It only
  registers a TypeScript loader, `require`s upstream modules, builds a loadout from their own
  factory (`createEmptyPlayer`) and data (`cdn/json/*.json`), and calls `PlayerVsNPCCalc`.
- The oracle's outputs are plain numbers (DPS, max hit, accuracy) used as test expectations. Our
  Java implementation is written from the wiki formula pages (osrs-dps-calc is GPL, so none of its code is copied).
- The driver is a dev tool only; it is never bundled with the plugin.

## Setup

Node v26.10.0 is installed. The repo uses Yarn 4.9.2, **vendored** in the repo
(`.yarn/releases/yarn-4.9.2.cjs`, `nodeLinker: node-modules`), so no corepack and no global install:

```bash
cd "tools/oracle/.cache"
git clone --depth 1 https://github.com/weirdgloop/osrs-dps-calc
cd osrs-dps-calc
git checkout 69eb3b45194c34c35a7f6aa976baea4f9b925ac4   # only if the shallow HEAD has moved; else fetch that SHA
node .yarn/releases/yarn-4.9.2.cjs install            # ~10 s, 788 packages
```

To bump the pin later: re-clone, record the new SHA here, and re-run the golden cases; any
changed expectation must be explained (upstream fix vs our bug).

## How the driver loads upstream code

Upstream calculation entry point: `src/lib/PlayerVsNPCCalc.ts` (`getDps()`, `getHitChance()`,
`getMaxAttackRoll()`, `getNPCDefenceRoll()`, `getDistribution().getMax()`). Their own Jest helper
`src/tests/utils/TestUtils.ts` was the model for how to build inputs.

Caveats handled in the driver (no upstream file is modified):

1. **TypeScript**: uses the repo's own `ts-node` devDependency with `transpileOnly` and
   `module: commonjs` (no type checking, so startup is ~0.6 s).
2. **Path alias** `@/*` -> `src/*`: patched via `Module._resolveFilename`.
3. **Browser/Next assets**: `src/utils.ts` imports potion `.png` files; `.png/.jpg/.webp/.svg/.css`
   are stubbed to `{}`. These are UI icons only, unused by the calc.
4. `src/state/PlayerStore.ts` pulls in `react` (`createContext`) and `mobx`; both load fine in plain
   Node. No DOM/jsdom needed. `axios` is imported by `utils.ts` but never called.
5. Monster `inputs` are set to upstream `INITIAL_MONSTER_INPUTS` (override via `monsterInputs`).
   `monsterCurrentHp` defaults to the monster's full HP.
6. Equipment bonuses and attack speed are computed by upstream
   `calculateEquipmentBonusesFromGear` / `calculateAttackSpeed`, exactly as their tests do.

## Command and I/O format

One process, **JSON lines in, JSON lines out** (one output line per input line, same order):

```bash
printf '%s\n' '{"skills":{"atk":99,"str":99,"def":99},"equipment":{"weapon":4151},"style":"Lash","monsterId":415}' \
  | node tools/oracle/driver.js
```

Input fields:

| field | meaning |
|---|---|
| `skills` | base levels, keys `atk str def ranged magic hp prayer mining herblore farming` (omitted = upstream default) |
| `boosts` | additive boosts per skill (e.g. potions), same keys |
| `prayers` | upstream `Prayer` enum names, e.g. `["PIETY"]` |
| `equipment` | slot -> item id; slots `head cape neck ammo weapon body shield legs hands feet ring` |
| `style` | combat style name as upstream names it (e.g. whip: `Flick`/`Lash`/`Deflect`); default = first style |
| `spell` | spell name (magic), e.g. `"Fire Surge"` |
| `potions` | upstream `Potion` names, e.g. `["SUPER_COMBAT"]`; boosts come from upstream's own potion functions (largest per skill) |
| `styleStance` | upstream stance name to pick between same-named styles (a staff's `Spell` is `Autocast`, `Defensive Autocast` or `Manual Cast`) |
| `buffs` | upstream `Player.buffs` fields, e.g. `{"onSlayerTask":true}` |
| `monsterId`, `monsterVersion?` | NPC id from `cdn/json/monsters.json`; version disambiguates duplicate ids |
| `monsterInputs` | overrides for upstream `Monster.inputs` (e.g. `monsterCurrentHp`, defence reductions) |

Output: `{"dps","maxHit","accuracy","attackSpeed","maxAttackRoll","npcDefRoll","style"}`
(`attackSpeed` in ticks), or `{"error": "..."}` for bad input (the process keeps running).

## Proven result

Input: 99 Attack / 99 Strength / 99 Defence, Abyssal whip (item 4151) only, **Lash (slash,
Controlled)**, no prayers, no boosts, vs Abyssal demon (NPC 415, version "Standard": Def 135,
slash def +20).

| quantity | oracle | by hand from wiki formulas |
|---|---|---|
| max hit | 25 | eff str = 99+1+8 = 108; floor(0.5 + 108*(82+64)/640) = floor(25.14) = **25** |
| attack roll | 15768 | (99+1+8)*(82+64) = **15768** |
| NPC def roll | 12096 | (135+9)*(20+64) = **12096** |
| accuracy | 0.6163992643794787 | 1 - (12096+2)/(2*(15768+1)) = **0.6163992643794787** |
| DPS | 3.2202910286492 | 0.61640*(25/2 + 1/26)/2.4 = **3.2202910286492** |
| attack speed | 4 ticks | whip speed 4 |

All values agree exactly. Also checked: Flick (Accurate, +0 str) gives max hit 24, matching
floor(0.5 + 107*146/640) = 24.

Wiki sources used for the hand check (fetched via `api.php?action=parse&prop=wikitext`):

- https://oldschool.runescape.wiki/w/Maximum_melee_hit (effective strength, style bonus
  Controlled +1, base damage = 0.5 + effStr*(strBonus+64)/640, floored)
- https://oldschool.runescape.wiki/w/Damage_per_second/Melee (monster def roll
  (Def+9)*(bonus+64); hit-chance formula; average damage adds 1/(max+1) because a successful
  0 becomes 1)

Note for step 08: the "successful 0 becomes 1" adjustment is part of the wiki DPS formula, so our
Java DPS must include it or it will disagree with the oracle in the 3rd significant figure.

## Batching for step 08

- Start **one** `node tools/oracle/driver.js` process; startup (~0.6 s) dominates, each case is
  sub-millisecond. Write all cases as JSON lines to stdin, read the same number of lines back.
- Generate cases from a script (e.g. `tools/oracle/cases/*.jsonl`), and commit only the
  **input + output pairs** as test fixtures (e.g. `src/test/resources/oracle/*.jsonl`) with the
  pinned SHA in a header/side file. Java tests then compare against the fixtures with no Node at
  test time, so `./gradlew build` never needs the clone.
- Include the upstream `style` echo in fixtures so a renamed style is caught.
- Compare DPS with a tight relative tolerance (e.g. 1e-9); max hit and rolls exactly.

## Not verified / limits

- Only one melee case was hand-checked. Ranged, magic (spells), special attacks, and
  set-effect/slayer-helm cases were not exercised yet; they go through the same calc path.
- Item ids must exist in upstream `equipment.json` (some items share stats under one id; upstream
  `EquipmentAliases.ts` handles aliases for its UI, the driver looks ids up directly).
- `monsterId` lookups without `monsterVersion` take the first match.

## Golden fixtures

`tools/oracle/golden.py <cases.json> <prefix>` (run from the repo root) reads a case list
(`tools/oracle/cases/core.json`: our monster key, item ids, style, potions/prayers by upstream enum name), **rejects any
case whose monster or items have different stats in our bundled data and in the oracle's data**, or that uses an
effect tag or elemental weakness outside the core, runs every case through one driver process, and writes
`src/test/resources/golden/<prefix>-<group>.json` with the oracle commit and our data's calc commit. Expected values
are never edited by hand; change the case list and re-run. Our data is calc `880ab3f3` (2026-11-11), the oracle clone
`69eb3b45` (2026-11-23): the stat check is what makes the two comparable.

## Effect fixtures

- `tools/oracle/effects_cases.py` writes `cases/effects.json` (241 cases, items by name/version); `golden.py --effects`
  turns it into `golden/effects-{slayer,salve,weakness,bane,rules,gear,magic}.json`. `--effects` allows effect tags
  and elemental weaknesses, checks that our weakness equals the oracle's, and always passes `buffs`
  (`onSlayerTask`, `inWilderness`; default false) to the driver and back into the fixture. Note the oracle's own
  defaults are `onSlayerTask: true` and `kandarinDiary: true` (enchanted bolt procs, not modelled by us).
- `tools/oracle/sweep.py` writes `cases/sweep.json` (gitignored, ~1 MB, deterministic): every bundled monster with
  stats equal to the oracle's (1,362 of 1,371) × whip / rune crossbow / Fire Surge / weakness spell.
  `golden.py --effects --compact` writes `golden/effects-sweep.json` (one case per line, 4,598 cases).
- The oracle's `PlayerStore` buff names were read at runtime (`createEmptyPlayer().buffs`), not from source.
