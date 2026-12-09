# DPS formulas — research notes

Researched 2026-12-08 from the OSRS Wiki only (MediaWiki `action=parse&prop=wikitext`; raw
responses cached in `tools/datagen/.cache/research/`). The source code of `weirdgloop/osrs-dps-calc`
was **not** read. Everything below is paraphrased; the URL beside each rule is where it came from.
Wiki content is CC BY-NC-SA 3.0 — attribute in the README.

Notation: `⌊x⌋` = floor. "Visible level" = current (boosted/drained) skill level.
`W(page)` = `https://oldschool.runescape.wiki/w/<page>`.

---

## 1. Shared pieces

### 1.1 Hit chance (all three styles)
Source: W(Damage_per_second/Melee) step 7; identical on W(Damage_per_second/Ranged), W(Damage_per_second/Magic), W(Magic) "Magic accuracy".

```
if atkRoll > defRoll:  hit = 1 - (defRoll + 2) / (2 * (atkRoll + 1))
else:                  hit = atkRoll / (2 * (defRoll + 1))
```
Derivation on the melee page: both sides roll uniformly on `[0, roll]`; attacker hits if its roll
is strictly greater.

### 1.2 Expected damage and DPS
Source: W(Damage_per_second/Melee) step 8 (same on Ranged/Magic pages).

```
avgPerAttack = hit * (maxHit / 2 + 1 / (maxHit + 1))     // a successful roll of 0 becomes 1
dps          = avgPerAttack / (attackSpeedTicks * 0.6)
```
- Tick = 0.6 s — W(Attack_speed).
- All combat spells: 5 ticks. Powered staves: 4 ticks, except Tumeken's shadow (5) and Eye of Ayak (3) — W(Attack_speed), W(Powered_staff).
- Ranged **rapid** style: weapon speed − 1 tick — W(Damage_per_second/Ranged) step 8.
- AoE (burst/barrage): multiply DPS by targets hit, max 9 — W(Damage_per_second/Magic) step 6.
- Global damage cap 200 per hit — W(Maximum_melee_hit) intro.

### 1.3 NPC defence roll
- **Melee / Ranged:** `defRoll = (npcDefenceLevel + 9) * (npcStyleDefBonus + 64)` — **confirmed** on
  W(Damage_per_second/Melee) step 6 (stab/slash/crush def bonus) and W(Damage_per_second/Ranged) step 6 (ranged def bonus).
- **Magic:** `defRoll = (npcMagicLevel + 9) * (npcMagicDefBonus + 64)` — the NPC's *Defence* level is not used —
  W(Damage_per_second/Magic) step 5, W(Magic) "Monster Magic defence". Exceptions using Defence level instead:
  Verzik Vitur and ice demon (W(Magic)).

### 1.4 Invisible style bonuses
Source: W(Combat_Options).
- Melee: accurate +3 Atk; aggressive +3 Str; defensive +3 Def; controlled +1 Atk/Str/Def.
- Ranged: accurate +3 Ranged (affects accuracy **and** damage); rapid 0; longrange +3 Def only.
- Magic (powered staves): accurate +3 Magic; longrange +1 Magic, +3 Def. **Autocast gives no invisible bonus.**

---

## 2. Melee

Sources: W(Maximum_melee_hit), W(Damage_per_second/Melee).

**Effective strength**
```
effStr = ⌊ ( ⌊(strLevel + potionBoost) * prayerStr⌋ + styleStr + 8 ) * voidMelee ⌋
```
prayerStr: Burst 1.05, Superhuman 1.10, Ultimate 1.15, Chivalry 1.18, Piety 1.23 (Zeal 1.28 also listed).
styleStr: aggressive 3, controlled 1, else 0. voidMelee: 1.1 with full (or elite) void melee, else 1.

**Max hit**
```
base   = ⌊ 0.5 + effStr * (strBonus + 64) / 640 ⌋        // equivalently ⌊(effStr*(strBonus+64) + 320) / 640⌋
maxHit = ⌊ base * gearBonus ⌋                              // floor after each multiplier when several apply
```
W(Maximum_melee_hit) step 3 shows special/passive multipliers applied as `⌊⌊base⌋ × bonus⌋`.

**Effective attack**
```
effAtk = ⌊ ( ⌊(atkLevel + potionBoost) * prayerAtk⌋ + styleAtk + 8 ) * voidMelee ⌋
```
prayerAtk: Clarity 1.05, Improved Reflexes 1.10, Incredible Reflexes 1.15, Chivalry 1.15, Piety 1.20 (Zeal 1.25).
styleAtk: accurate 3, controlled 1, else 0.

**Attack roll**
```
atkRoll = ⌊ effAtk * (styleAtkBonus + 64) * gearBonus ⌋   // styleAtkBonus = stab/slash/crush of the chosen style
```
"Gear bonus is the same as in Step Two" (slayer/salve) — W(Damage_per_second/Melee) step 4.

---

## 3. Ranged

Sources: W(Maximum_ranged_hit) (transcluded into W(Damage_per_second/Ranged)).

**Effective ranged strength** (damage)
```
effRStr = ⌊ ( ⌊(rangedLevel + boost) * prayerRStr⌋ + styleBonus + 8 ) * voidRStr ⌋
```
prayerRStr: Sharp Eye 1.05, Hawk Eye 1.10, Eagle Eye 1.15, Deadeye 1.18, **Rigour 1.23**.
styleBonus: accurate 3, else 0. voidRStr: 1.1 void ranged, **1.125 elite void ranged**.

**Max hit**
```
maxHit = ⌊ ⌊ 0.5 + effRStr * (rangedStrBonus + 64) / 640 ⌋ * gearBonus ⌋
```

**Effective ranged attack** (accuracy) — W(Damage_per_second/Ranged) step 4
```
effRAtk = ⌊ ( ⌊(rangedLevel + boost) * prayerRAtk⌋ + styleBonus + 8 ) * voidRAtk ⌋
```
prayerRAtk same as above except **Rigour 1.20**. voidRAtk: 1.1 for both normal and elite.

**Attack roll**
```
atkRoll = ⌊ effRAtk * (rangedAtkBonus + 64) * gearBonus ⌋
```
Twisted bow's accuracy modifier is part of gearBonus and multiplies with slayer/salve — W(Damage_per_second/Ranged) step 5.

---

## 4. Magic

### 4.1 Accuracy — W(Damage_per_second/Magic) steps 2–4
```
effMagic = ⌊ ⌊(magicLevel + boost) * prayerMagic⌋ * voidMagic + (2 if accurate on a powered staff) + 9 ⌋
atkRoll  = ⌊ effMagic * (magicAtkBonus + 64) * gearBonus ⌋
```
prayerMagic: Mystic Will 1.05, Lore 1.10, Might 1.15, Vigour 1.18, Augury 1.25.
voidMagic: 1.45 (void mage helm + set, normal or elite — W(Void_Knight_equipment), W(Elite_Void_Knight_equipment)).
gearBonus on this page: 1.15 for slayer helm (i) on task or imbued salve on undead (see ambiguity A3).
Note the void multiplier is applied **before** the +9 here, unlike melee/ranged.

### 4.2 Base max hit — W(Maximum_magic_hit) step 1
- Visible Magic level does **not** raise spell max hit, except Magic Dart, salamanders, tridents and
  sanguinesti staff (W(Damage_per_second/Magic)); the max-hit page also lists other powered staves.
- Spellbook bases (selected, task-relevant): Strike 8, Bolt 12, Blast 16, Wave 20, Surge 24, Crumble Undead 15,
  Iban Blast 25, god spells 20; Rush 13–16, Burst 17–22, Blitz 23–26, Barrage 27–30 (Smoke/Shadow/Blood/Ice);
  Arceuus: Ghostly 12, Skeletal 17, Undead Grasp 24, Inferior/Superior/Dark Demonbane 16/23/30.
  Footnote: lower-tier air/water/earth spells take the max hit of the highest unlocked fire spell of that tier.
- Magic-scaling bases (`M` = visible Magic level): Magic Dart ⌊M/10⌋+10 (⌊M/6⌋+13 from slayer's staff (e) on task);
  Trident of the seas ⌊M/3⌋−5; Trident of the swamp ⌊M/3⌋−2; Sanguinesti ⌊M/3⌋; Tumeken's shadow ⌊M/3⌋+1;
  Warped sceptre ⌊(8M+96)/37⌋; Accursed sceptre ⌊M/3⌋−6; Thammaron's ⌊M/3⌋−8; Eye of Ayak ⌊M/3⌋−6;
  salamanders ⌊0.5 + k·M/640⌋ with k = 120 (swamp lizard), 123 (orange), 141 (red), 156 (black), 172 (tecu).

### 4.3 Max hit pipeline — W(Maximum_magic_hit) steps 1–4 (missing modifiers = 0 if additive, 1 if multiplicative)
```
effBase = ⌊ base + chaosGauntlets(3, bolt spells) + elementalAmulet(2) + elementalFragment(2) + charge(10, god spell+cape) ⌋

primary = ⌊ effBase * (1 + min(1, (magicDmg% - voidBonus) * shadowMult) + voidBonus
                         + salveBonus + avariceBonus + uniqueStaffBonus + virtusBonus + prayerBonus) ⌋
    voidBonus 0.05 (elite void mage) · shadowMult 3 (Tumeken's shadow own spell, outside ToA) else 1
    salveBonus 0.15 salve(i) / 0.20 salve(ei) on undead · uniqueStaffBonus 0.10 smoke battlestaff / mystic smoke /
    twinflame on standard-book spells · prayerBonus Lore .01, Might .02, Vigour .03, Augury .04

beforeTome = ⌊ ⌊⌊⌊⌊primary * slayerBonus⌋ * dragonbane⌋ * sceptreWildy⌋ * specBonus⌋ + ⌊effBase * elementalWeakness⌋ ⌋
    slayerBonus 1.15 (black mask (i) / slayer helm (i), on task); forced to 1.00 if an imbued salve applies
    dragonbane 1.40 wand / 1.25 DHCB / 1.20 DHL (any equipped dragonbane weapon counts for manual casts)
    elementalWeakness = NPC weakness % as a fraction, applied to effBase, NOT to primary

preRollMax = ⌊ beforeTome * tome ⌋          // tome 1.10 vs NPCs: tome of fire/water/earth with matching standard-book element spell

maxHit = ⌊⌊⌊ (preRollMax + ⌊⌊preRollMax * markOfDarkness⌋ * demonbaneVuln⌋) * ahrimsDamned⌋ * cwBracelet⌋ * damageReduction⌋
    markOfDarkness 0.25 (0.50 with purging staff) for demonbane spells on demons
    damageReduction e.g. zogres 0.25 (0.50 with Crumble Undead)
```
Elemental weakness formula restated on W(Elemental_weakness):
`⌊⌊base × (1+magicDmg%)⌋ × (1+slayer/salve%)⌋ + ⌊base × weakness%⌋` — consistent with the above.

---

## 5. Task-relevant modifiers

| Modifier | Accuracy | Damage | Style / condition | Stacking notes | Source |
|---|---|---|---|---|---|
| Black mask / Slayer helmet | ×7/6 | ×7/6 | melee, on task | not with salve (salve wins) | W(Slayer_helmet), W(Black_mask), W(Maximum_melee_hit) |
| Black mask (i) / Slayer helm (i) | +melee ×7/6, ranged ×1.15, magic ×1.15 | same | on task | magic dmg is the separate `slayerBonus` multiplier (§4.3); not with salve | W(Slayer_helmet_(i)), W(Maximum_ranged_hit), W(Maximum_magic_hit) |
| Salve amulet | ×7/6 | ×7/6 | melee vs undead | overrides slayer helm; stacks with void | W(Salve_amulet) |
| Salve amulet (e) | ×1.2 | ×1.2 | melee vs undead | as above | W(Salve_amulet) |
| Salve amulet (i) | melee/ranged ×7/6, magic +15% | same | vs undead | magic dmg additive (`salveBonus` 0.15) | W(Salve_amulet), W(Maximum_magic_hit) |
| Salve amulet (ei) | ×1.2 all styles | ×1.2 melee/ranged; magic +0.20 additive | vs undead | as above | W(Salve_amulet_(ei)) |
| Void melee | eff. level ×1.1 | eff. level ×1.1 | full set + melee helm | applied to effective level, not roll | W(Void_Knight_equipment) |
| Void ranged / elite | ×1.1 / ×1.1 | ×1.1 / ×1.125 | eff. level | | W(Elite_Void_Knight_equipment) |
| Void magic / elite | eff. level ×1.45 | +0 / +0.05 additive | | | W(Elite_Void_Knight_equipment), W(Maximum_magic_hit) |
| Silverlight, Darklight | +60% (see A5) | +60% | melee vs demons | × demonbane vulnerability | W(Demonbane_weapons), W(Darklight) |
| Arclight (charged), Emberlight | +70% | +70% | melee vs demons | Arclight uncharged: 60% | W(Arclight), W(Emberlight) |
| Scorching bow | +30% | +30% | ranged vs demons | dmg **additive** with slayer (i) → 1.45 | W(Scorching_bow) |
| Demonbane spells | +20% (+40% with Mark of Darkness; +80% with purging staff) | +25% (+50%) post-roll, Mark only | magic vs demons | applied after magic dmg bonuses | W(Demonbane_spells), W(Maximum_magic_hit) |
| Demonbane vulnerability | scales the bane %: e.g. 70% vuln → Emberlight 49% | | per-NPC | Duke 0.7, Yama 1.2, ice demon 1.15… | W(Demon_(attribute)) |
| Dragon hunter lance | +20% | +20% | melee vs draconic | multiplicative with void and with (salve **or** slayer) | W(Dragon_hunter_lance), W(Dragonbane_weapons) |
| Dragon hunter crossbow | +30% | +25% | ranged vs draconic | **additive** with slayer (i); multiplicative with void/salve | W(Dragon_hunter_crossbow) |
| Dragon hunter wand | +75% | +40% | magic vs draconic | multiplicative with slayer (i)/void | W(Dragon_hunter_wand) |
| Leaf-bladed battleaxe | — | +17.5% | vs turoth/kurask | "stacks with slayer helmet" | W(Leaf-bladed_battleaxe) |
| Leaf-bladed sword/spear | — | none | required to damage turoth/kurask | | W(Leaf-bladed_sword) |
| Keris | — | ×1.33; 1/51 chance ×3 (on top) | vs kalphite/scabarite | `⌊base×1.33⌋`, crit `⌊base×1.33×3⌋` | W(Keris), W(Maximum_melee_hit) |
| Twisted bow | formula below, cap 140% | formula below, cap 250% | ranged | multiplies with slayer/salve | W(Twisted_bow) |
| Crystal armour w/ crystal bow or Bowfa | helm 5%, body 15%, legs 10% (30%) | 2.5%, 7.5%, 5% (15%) | ranged | dmg multiplied by slayer (i): body+legs → ≈1.29375 | W(Crystal_armour) |
| Inquisitor's armour | +0.5% helm, +1% body, +1% skirt | same | crush only | total 1.025 | W(Inquisitor's_armour), W(Maximum_melee_hit) |
| Obsidian armour set (helm+body+legs) | +10% | +10% | obsidian melee weapons | stacks with berserker | W(Obsidian_armour) |
| Berserker necklace | (has negative accuracy stats) | +20% | obsidian melee weapons | max-hit table lists set+necklace as 1.3; stacks with slayer helm and void | W(Berserker_necklace), W(Maximum_melee_hit) |
| Tome of fire | — | ×1.10 (`tome`) | standard-book fire spells | multiplicative with magic dmg | W(Tome_of_fire) |
| Tome of water | +20% | ×1.10 | standard-book water spells | not ice spells | W(Tome_of_water) |
| Smoke battlestaff / mystic smoke | +10% | +0.10 additive (`uniqueStaffBonus`) | standard-book spells | | W(Smoke_battlestaff), W(Maximum_magic_hit) |
| Chaos gauntlets | — | +3 to base | bolt spells | added before magic dmg % | W(Chaos_gauntlets) |
| Elemental weakness | +1% per weakness % | `+⌊effBase × w⌋` | standard-book strike/bolt/blast/wave/surge of matching element | not Ancients, not god spells | W(Elemental_weakness) |
| Viggora's / Ursine chainmace (charged) | — | ×1.5 | wilderness | | W(Maximum_melee_hit) |
| Craw's / Webweaver bow | — | ×1.5 | wilderness | additive with slayer (i) → 1.65; multiplicative with salve | W(Maximum_ranged_hit) |
| Blisterwood flail | +5% | +25% | vs vampyres | | W(Blisterwood_flail), W(Maximum_melee_hit) |
| Ivandis flail | — | +20% | vs vampyres | | W(Ivandis_flail) |
| Efaritay's aid | +15% (silver weapons) | +10% | vs vampyres | stacks with black mask/slayer helm | W(Efaritay's_aid) |

**Twisted bow** (W(Twisted_bow)), `m` = max(target Magic level, target magic attack bonus), capped at 250 outside CoX (350 inside):
```
accuracy% = 140 + (3m - 10)/100 - (3m/10 - 100)^2 / 100     clamp [0, 140]
damage%   = 250 + (3m - 14)/100 - (3m/10 - 140)^2 / 100     clamp [0, 250]
```
(The page writes `10×3×Magic/10`, i.e. `3m`.) Applied as a percentage multiplier (100% = unchanged).

---

## 6. Ordering (as the wiki states it)

**Melee** — W(Maximum_melee_hit), W(Damage_per_second/Melee):
1. Level + potion → × prayer → floor → + style + 8 → × void → floor (= effective level).
2. Max hit: `⌊0.5 + eff × (bonus+64)/640⌋`, then × target-specific gear bonus (slayer **or** salve), floor; further
   passive/special multipliers each `⌊prev × m⌋`.
3. Attack roll: `eff × (bonus+64)` × gear bonus → floor.
4. Mod Ash (quoted on W(Dragonbane_weapons)): void first, then salve, then dragonbane on top — i.e. salve/slayer before
   dragonbane, each multiplicative.

**Ranged** — W(Maximum_ranged_hit), W(Damage_per_second/Ranged): same shape as melee. Gear bonus = slayer(i) 1.15 or
salve(i) 7/6 / (ei) 1.2; tbow multiplies on top. Damage exceptions that are **additive** with slayer(i): DHCB (+0.25),
scorching bow (+0.30), Craw's/Webweaver (+0.5). Bolt-effect multipliers (diamond 1.15, dragonstone 1.45, onyx 1.15,
opal 1.25) apply only when the effect procs.

**Magic** — W(Maximum_magic_hit): base + flat adds (floor) → × (1 + additive pool incl. magic dmg %, salve, smoke
staff, prayer, elite void) floor → × slayer(i) floor → × dragonbane floor → × wildy sceptre floor → × spec floor →
+ ⌊effBase × elemental weakness⌋ (floor) → × tome floor → post-roll: Mark of Darkness, Ahrim's, CW bracelet,
damage reduction (each floored). Accuracy: §4.1.

---

## 7. Slayer-specific NPC rules (task-info / curated data, not DPS-engine math)

- **Turoth, Kurask:** damageable only by leaf-bladed spear/sword/battleaxe, broad arrows, broad bolts (incl. amethyst
  broad), or Magic Dart; cannon useless — W(Turoth), W(Kurask). Kurask also take burn damage.
- **Gargoyle:** cannot be killed normally; finish with rock hammer / rock thrownhammer / granite hammer at ≤8 HP
  ("Gargoyle smasher" perk auto-uses it) — W(Gargoyle).
- **Rockslug:** bag of salt at ≤4 HP ("Slug salter" perk) or brine sabre — W(Rockslug).
- **Zogre / skogre:** non-brutal damage ×0.25 (Crumble Undead ×0.5); brutal arrows effective — W(Zogre), W(Maximum_magic_hit).
- **Vampyres (tiers):** tier 1 any weapon; tier 2 immune to non-silver (Efaritay's aid lets regular weapons deal half);
  tier 3 (vyres) only Ivandis/blisterwood flail (blisterwood sickle also listed) — W(Vampyre), W(Efaritay's_aid).
  Silver demonbane swords get +10% vs tier 1 and can hurt tier 2 — W(Arclight), W(Silverlight).
- **Tormented demons:** fire shield −20% damage from non-demonbane/non-abyssal weapons; dropped after first hit and
  after each fire bomb; slower weapons get bonus damage while shield is down (no formula on page); "defenseless"
  windows give 100% accuracy; they swap protection prayer every 150 damage — W(Tormented_Demon).
- **Undead** (salve applies) excludes wights/Barrows, ghasts, ghouls, skeletal wyverns, vampyres — W(Undead_(attribute)).
- **Draconic** excludes Elvarg, revenant dragons, Zulrah — W(Dragonbane_weapons), W(Dragon_(attribute)).
- Slayer-helm bonus does not apply outside Konar/Krystilia's assigned area, nor to awakened DT2 bosses — W(Slayer_helmet).

---

## 8. Ambiguities / conflicts on the wiki

- **A1 Magic effective level:** W(Damage_per_second/Magic) uses `+9` (+2 extra on powered-staff accurate); W(Magic) table
  uses `×prayer + 8`; W(Combat_Options) says powered-staff accurate +3, longrange +1, autocast 0. These agree for staves
  (8+3 = 9+2, 8+1 = 9) but disagree for autocast/manual spells (+8 vs +9). Verify with the oracle.
- **A2 Void magic placement:** DPS/Magic multiplies 1.45 before adding +9; melee/ranged multiply after +8.
- **A3 Magic accuracy gear bonus:** DPS/Magic says ×1.15 for slayer(i) *or imbued salve*; W(Salve_amulet) says
  salve (ei) gives 20% magic accuracy. Likely DPS/Magic is stale for (ei).
- **A4 Ranged gear-bonus ordering:** attack roll writes `⌊eff × (bonus+64) × gear⌋` (one floor); max hit floors base then gear.
  With several multipliers (tbow × slayer × DHCB) the floor sequence is not stated.
- **A5 Silverlight/Darklight accuracy:** W(Demonbane_weapons) table lists "Damage bonus: 60%" only; W(Darklight) and
  W(Silverlight) say 60% accuracy and damage.
- **A6 Berserker + obsidian:** item pages give 20% (necklace) and 10% (set) separately; W(Maximum_melee_hit) lists
  a single 1.3 — implies additive, but not stated explicitly.
- **A7 Leaf-bladed battleaxe 17.5%:** "stacks with slayer helmet" — additive vs multiplicative not stated.
- **A8 Elemental weakness accuracy:** "+1% magic accuracy per %" — whether it multiplies the attack roll or adds to
  the gear bonus, and its floor position, is not stated.
- **A9 Demonbane / Keris / flail order vs slayer:** the wiki gives no explicit floor order for these relative to slayer
  helm on max hit or attack roll (only Mod Ash's void → salve → dragonbane quote).
- **A10 Twisted bow:** flooring/integer arithmetic of the formula is not shown; the Mod Kieren quote form differs slightly
  in layout from the rendered math.
- **A11 Tormented demon** shield-down weapon-speed bonus has no formula on the page.
- **A12 Dragon hunter wand vs salve (i):** W(Dragon_hunter_wand) says it does not stack with salve (i); an HTML comment on
  W(Dragonbane_weapons) flags this as doubtful.
- **A13 Zeal** (1.28 str / 1.25 atk) appears in melee tables; not otherwise researched here.

## 9. URLs used
- https://oldschool.runescape.wiki/w/Maximum_melee_hit
- https://oldschool.runescape.wiki/w/Damage_per_second/Melee
- https://oldschool.runescape.wiki/w/Accuracy
- https://oldschool.runescape.wiki/w/Damage_per_second/Ranged
- https://oldschool.runescape.wiki/w/Maximum_ranged_hit
- https://oldschool.runescape.wiki/w/Damage_per_second/Magic
- https://oldschool.runescape.wiki/w/Maximum_magic_hit
- https://oldschool.runescape.wiki/w/Magic
- https://oldschool.runescape.wiki/w/Elemental_weakness
- https://oldschool.runescape.wiki/w/Combat_Options
- https://oldschool.runescape.wiki/w/Attack_speed
- https://oldschool.runescape.wiki/w/Powered_staff
- https://oldschool.runescape.wiki/w/Trident_of_the_seas
- https://oldschool.runescape.wiki/w/Slayer_helmet
- https://oldschool.runescape.wiki/w/Slayer_helmet_(i)
- https://oldschool.runescape.wiki/w/Black_mask
- https://oldschool.runescape.wiki/w/Salve_amulet
- https://oldschool.runescape.wiki/w/Salve_amulet_(ei)
- https://oldschool.runescape.wiki/w/Undead_(attribute)
- https://oldschool.runescape.wiki/w/Void_Knight_equipment
- https://oldschool.runescape.wiki/w/Elite_Void_Knight_equipment
- https://oldschool.runescape.wiki/w/Demonbane_weapons
- https://oldschool.runescape.wiki/w/Demon_(attribute)
- https://oldschool.runescape.wiki/w/Silverlight
- https://oldschool.runescape.wiki/w/Darklight
- https://oldschool.runescape.wiki/w/Arclight
- https://oldschool.runescape.wiki/w/Emberlight
- https://oldschool.runescape.wiki/w/Scorching_bow
- https://oldschool.runescape.wiki/w/Demonbane_spells
- https://oldschool.runescape.wiki/w/Dragonbane_weapons
- https://oldschool.runescape.wiki/w/Dragon_(attribute)
- https://oldschool.runescape.wiki/w/Dragon_hunter_lance
- https://oldschool.runescape.wiki/w/Dragon_hunter_crossbow
- https://oldschool.runescape.wiki/w/Dragon_hunter_wand
- https://oldschool.runescape.wiki/w/Leaf-bladed_battleaxe
- https://oldschool.runescape.wiki/w/Leaf-bladed_sword
- https://oldschool.runescape.wiki/w/Leaf-bladed_spear
- https://oldschool.runescape.wiki/w/Broad_arrows
- https://oldschool.runescape.wiki/w/Broad_bolts
- https://oldschool.runescape.wiki/w/Amethyst_broad_bolts
- https://oldschool.runescape.wiki/w/Turoth
- https://oldschool.runescape.wiki/w/Kurask
- https://oldschool.runescape.wiki/w/Keris
- https://oldschool.runescape.wiki/w/Kalphite_(attribute)
- https://oldschool.runescape.wiki/w/Twisted_bow
- https://oldschool.runescape.wiki/w/Crystal_armour
- https://oldschool.runescape.wiki/w/Crystal_bow
- https://oldschool.runescape.wiki/w/Bow_of_faerdhinen
- https://oldschool.runescape.wiki/w/Inquisitor's_armour
- https://oldschool.runescape.wiki/w/Obsidian_armour
- https://oldschool.runescape.wiki/w/Berserker_necklace
- https://oldschool.runescape.wiki/w/Tome_of_fire
- https://oldschool.runescape.wiki/w/Tome_of_water
- https://oldschool.runescape.wiki/w/Smoke_battlestaff
- https://oldschool.runescape.wiki/w/Chaos_gauntlets
- https://oldschool.runescape.wiki/w/Tormented_Demon
- https://oldschool.runescape.wiki/w/Vampyre
- https://oldschool.runescape.wiki/w/Efaritay's_aid
- https://oldschool.runescape.wiki/w/Blisterwood_flail
- https://oldschool.runescape.wiki/w/Ivandis_flail
- https://oldschool.runescape.wiki/w/Gargoyle
- https://oldschool.runescape.wiki/w/Rockslug
- https://oldschool.runescape.wiki/w/Zogre

---

## 10. Effect identifiers

Added. `equipment.json` items carry these tags (from `data/curated/equipment-effects.json`, which
selects items by name/version and cites a wiki page per tag). The DPS engine (steps 08-09) keys on them;
the numbers live in the sections cited, not in the data. Set bonuses are tagged per piece; the engine decides
when a set is complete.

| Id | Meaning | Source |
|---|---|---|
| `SLAYER_HELM` | Black mask / slayer helmet: melee accuracy and damage ×7/6 on task (§5). | https://oldschool.runescape.wiki/w/Slayer_helmet |
| `SLAYER_HELM_I` | Imbued: melee ×7/6, ranged ×1.15, magic accuracy ×1.15 and magic `slayerBonus` 1.15, on task (§4.3, §5). | https://oldschool.runescape.wiki/w/Slayer_helmet_(i) |
| `SALVE` | Salve amulet: melee ×7/6 vs undead; replaces the slayer bonus (§5). | https://oldschool.runescape.wiki/w/Salve_amulet |
| `SALVE_E` | Salve amulet (e): melee ×1.2 vs undead (§5). | https://oldschool.runescape.wiki/w/Salve_amulet |
| `SALVE_I` | Salve amulet(i): melee/ranged ×7/6, magic +0.15 additive `salveBonus`, vs undead (§5). | https://oldschool.runescape.wiki/w/Salve_amulet |
| `SALVE_EI` | Salve amulet(ei): ×1.2 all styles, magic +0.20 additive, vs undead (§5). | https://oldschool.runescape.wiki/w/Salve_amulet_(ei) |
| `VOID_MELEE_HELM` | Void set piece; melee set = melee helm + top + robe + gloves (§5). | https://oldschool.runescape.wiki/w/Void_Knight_equipment |
| `VOID_RANGED_HELM` | Void set piece; ranged set uses this helm (§5). | https://oldschool.runescape.wiki/w/Void_Knight_equipment |
| `VOID_MAGE_HELM` | Void set piece; magic set uses this helm (§5). | https://oldschool.runescape.wiki/w/Void_Knight_equipment |
| `VOID_TOP` | Void set piece (body). | https://oldschool.runescape.wiki/w/Void_Knight_equipment |
| `VOID_ROBE` | Void set piece (legs). | https://oldschool.runescape.wiki/w/Void_Knight_equipment |
| `VOID_GLOVES` | Void set piece (hands). | https://oldschool.runescape.wiki/w/Void_Knight_equipment |
| `ELITE_VOID_TOP` | Counts as VOID_TOP; with ELITE_VOID_ROBE makes the elite set (ranged dmg 1.125, magic +0.05). | https://oldschool.runescape.wiki/w/Elite_Void_Knight_equipment |
| `ELITE_VOID_ROBE` | Counts as VOID_ROBE; see ELITE_VOID_TOP. | https://oldschool.runescape.wiki/w/Elite_Void_Knight_equipment |
| `SILVERLIGHT` | Demonbane melee 60% (× demonbane vulnerability) (§5, A5). | https://oldschool.runescape.wiki/w/Silverlight |
| `DARKLIGHT` | Demonbane melee 60%; also inactive (uncharged) Arclight (§5). | https://oldschool.runescape.wiki/w/Darklight |
| `ARCLIGHT` | Demonbane melee 70% (charged) (§5). | https://oldschool.runescape.wiki/w/Arclight |
| `EMBERLIGHT` | Demonbane melee 70% (§5). | https://oldschool.runescape.wiki/w/Emberlight |
| `SCORCHING_BOW` | Demonbane ranged 30%, damage additive with slayer (i) (§5). | https://oldschool.runescape.wiki/w/Scorching_bow |
| `PURGING_STAFF` | Doubles demonbane spell bonuses under Mark of Darkness (§5). | https://oldschool.runescape.wiki/w/Demonbane_spells |
| `DRAGON_HUNTER_LANCE` | Melee vs draconic +20% accuracy and damage (§5). | https://oldschool.runescape.wiki/w/Dragon_hunter_lance |
| `DRAGON_HUNTER_CROSSBOW` | Ranged vs draconic +30% accuracy, +25% damage additive with slayer (i) (§5). | https://oldschool.runescape.wiki/w/Dragon_hunter_crossbow |
| `DRAGON_HUNTER_WAND` | Magic vs draconic +75% accuracy, +40% damage (§5, A12). | https://oldschool.runescape.wiki/w/Dragon_hunter_wand |
| `LEAF_BLADED_BATTLEAXE` | +17.5% damage vs turoth/kurask (§5, A7). | https://oldschool.runescape.wiki/w/Leaf-bladed_battleaxe |
| `LEAF_BLADED` | Can damage turoth and kurask (§7). | https://oldschool.runescape.wiki/w/Turoth |
| `BROAD_AMMO` | Broad arrows/bolts: can damage turoth and kurask (§7). | https://oldschool.runescape.wiki/w/Kurask |
| `KERIS` | ×1.33 damage vs kalphites/scabarites, 1/51 triple hit (§5). | https://oldschool.runescape.wiki/w/Keris |
| `TWISTED_BOW` | Accuracy/damage scale with target Magic (§5 formula). | https://oldschool.runescape.wiki/w/Twisted_bow |
| `CRYSTAL_HELM` | Crystal armour piece: with CRYSTAL_BOW, accuracy +5%, damage +2.5% (§5). | https://oldschool.runescape.wiki/w/Crystal_armour |
| `CRYSTAL_BODY` | Crystal armour piece: accuracy +15%, damage +7.5% (§5). | https://oldschool.runescape.wiki/w/Crystal_armour |
| `CRYSTAL_LEGS` | Crystal armour piece: accuracy +10%, damage +5% (§5). | https://oldschool.runescape.wiki/w/Crystal_armour |
| `CRYSTAL_BOW` | Crystal bow / bow of Faerdhinen: the weapons crystal armour boosts (§5). | https://oldschool.runescape.wiki/w/Crystal_armour |
| `INQUISITOR_HELM` | Inquisitor piece: crush +0.5% (set total 1.025) (§5). | https://oldschool.runescape.wiki/w/Inquisitor's_armour |
| `INQUISITOR_BODY` | Inquisitor piece: crush +1% (§5). | https://oldschool.runescape.wiki/w/Inquisitor's_armour |
| `INQUISITOR_LEGS` | Inquisitor piece: crush +1% (§5). | https://oldschool.runescape.wiki/w/Inquisitor's_armour |
| `OBSIDIAN_HELM` | Obsidian set piece; set +10% with OBSIDIAN_WEAPON (§5). | https://oldschool.runescape.wiki/w/Obsidian_armour |
| `OBSIDIAN_BODY` | Obsidian set piece. | https://oldschool.runescape.wiki/w/Obsidian_armour |
| `OBSIDIAN_LEGS` | Obsidian set piece. | https://oldschool.runescape.wiki/w/Obsidian_armour |
| `OBSIDIAN_WEAPON` | Obsidian melee weapons boosted by the set and berserker necklace (§5). | https://oldschool.runescape.wiki/w/Obsidian_armour |
| `BERSERKER_NECKLACE` | +20% damage with OBSIDIAN_WEAPON (§5, A6). | https://oldschool.runescape.wiki/w/Berserker_necklace |
| `TOME_OF_FIRE` | Standard-book fire spells ×1.10 damage (`tome`) (§4.3). | https://oldschool.runescape.wiki/w/Tome_of_Fire |
| `TOME_OF_WATER` | Standard-book water spells ×1.10 damage, +20% accuracy (§5). | https://oldschool.runescape.wiki/w/Tome_of_water |
| `TOME_OF_EARTH` | Standard-book earth spells ×1.10 damage (wiki Tome of Earth). | https://oldschool.runescape.wiki/w/Tome_of_Earth |
| `SMOKE_STAFF` | Standard-book spells +10% accuracy, +0.10 `uniqueStaffBonus` (§4.3). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `CHAOS_GAUNTLETS` | +3 base max hit on bolt spells (§4.3). | https://oldschool.runescape.wiki/w/Chaos_gauntlets |
| `WILDERNESS_MELEE` | Charged Viggora's/Ursine chainmace ×1.5 in the Wilderness (§5). | https://oldschool.runescape.wiki/w/Viggora's_chainmace |
| `WILDERNESS_RANGED` | Charged Craw's/Webweaver bow ×1.5 in the Wilderness, additive with slayer (i) (§5). | https://oldschool.runescape.wiki/w/Maximum_ranged_hit |
| `WILDERNESS_MAGIC` | Charged Thammaron's/Accursed sceptre `sceptreWildy` multiplier (§4.3). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `BLISTERWOOD_FLAIL` | Vs vampyres +5% accuracy, +25% damage (§5). | https://oldschool.runescape.wiki/w/Blisterwood_flail |
| `IVANDIS_FLAIL` | Vs vampyres +20% damage (§5). | https://oldschool.runescape.wiki/w/Ivandis_flail |
| `EFARITAYS_AID` | Vs vampyres with silver weapons +15% accuracy, +10% damage (§5). | https://oldschool.runescape.wiki/w/Efaritay's_aid |
| `SLAYERS_STAFF_E` | Magic Dart max hit ⌊M/6⌋+13 on task (§4.2). | https://oldschool.runescape.wiki/w/Magic_Dart |
| `POWERED_TRIDENT_OF_THE_SEAS` | Built-in spell ⌊M/3⌋−5 (§4.2). | https://oldschool.runescape.wiki/w/Trident_of_the_Seas_(e) |
| `POWERED_TRIDENT_OF_THE_SWAMP` | Built-in spell ⌊M/3⌋−2 (§4.2). | https://oldschool.runescape.wiki/w/Trident_of_the_Swamp_(e) |
| `POWERED_SANGUINESTI` | Built-in spell ⌊M/3⌋ (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `POWERED_TUMEKENS_SHADOW` | Built-in spell ⌊M/3⌋+1; magic damage ×3 (§4.2, §4.3). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `POWERED_WARPED_SCEPTRE` | Built-in spell ⌊(8M+96)/37⌋ (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `POWERED_ACCURSED_SCEPTRE` | Built-in spell ⌊M/3⌋−6 (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `POWERED_THAMMARONS_SCEPTRE` | Built-in spell ⌊M/3⌋−8 (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `POWERED_EYE_OF_AYAK` | Built-in spell ⌊M/3⌋−6 (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `SALAMANDER_SWAMP_LIZARD` | Salamander magic ⌊0.5 + 120·M/640⌋ (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `SALAMANDER_ORANGE` | Salamander magic k = 123 (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `SALAMANDER_RED` | Salamander magic k = 141 (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `SALAMANDER_BLACK` | Salamander magic k = 156 (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |
| `SALAMANDER_TECU` | Salamander magic k = 172 (§4.2). | https://oldschool.runescape.wiki/w/Maximum_magic_hit |

---

## 11. Settled (against the osrs-dps-calc reference calculator, 73 core cases)

- **A1 resolved:** magic effective level = ⌊visible Magic × prayer⌋ + invisible style bonus + **9**. Autocast and manual
  casts add 0 (+9 total); powered-staff Accurate adds the data's "+2 Magic" (= Combat Options' +3 with +8). 28 cases
  fail with +8.
- **Flat armour** (W(Flat_armour)): subtracted from every successful melee/ranged hit after the "0 → 1" rule,
  negative values adding damage, never below 0; player magic ignores it. Verified against the oracle on lizardman
  brute and mutated terrorbird (flat armour −2): average per hit = mean(max(1, roll)) + 2 exactly.
- **Tumeken's shadow** (W(Tumeken's_shadow)): the built-in spell triples the worn equipment's magic **attack** bonus too,
  not only magic damage (cap 100% damage). Four in ToA, not modelled.
- **Elemental tier rule** (footnote on W(Maximum_magic_hit)): air/water/earth spells take the highest base of their tier
  unlocked at the visible Magic level (Wind Strike 4 at Magic 5, 8 at 13+). Matches the oracle.
- **Ammo:** arrows/bolts in the ammo slot add ranged strength only to bows and crossbows that fire them; thrown weapons
  (knives, darts, blowpipes), chinchompas and the crystal bow ignore them (W(Ranged_Strength)). Matches the oracle.
- **Sanguinesti staff** base is ⌊M/3⌋ (W(Maximum_magic_hit) table, W(Sanguinesti_staff)); its life-leech passive
  (1/5 of successful hits deal +8) is a step-09 effect.
- **Oracle discrepancy (kept, explained in `GoldenCoreDpsTest`):** the oracle averages Magic Dart hits as max/2, i.e. it
  does not push a successful 0 up to 1 for that spell. W(Successful_hit) stage 2 states the rule for every player hit,
  so the engine keeps it.
- Potions (each wiki page): Attack/Strength 3 + 10%, Super attack/strength/combat 5 + 15%, Ranging 4 + 10%, Magic
  potion +4, Imbued heart 1 + 10%, Saturated heart 4 + 10%, all floored, from the real level. Unarmed attack speed 4
  (W(Attack_speed)).
- Still open for step 09: A2 (void magic placement), A3–A12.

---

## 12. Settled (against the oracle: `golden/effects-*.json`, 241 effect cases + 4,598-case monster sweep)

Where the oracle and a wiki page disagree, the engine follows the wiki and the test records the difference
(`GoldenEffectsDpsTest.KNOWN`, `MonsterSweepDpsTest.NOT_MODELLED`, `combat/UNSUPPORTED.md`).

- **A2 void magic:** ×1.45 multiplies floor(Magic × prayer) **+ style bonus + 9**, like melee/ranged (oracle); the
  DPS/Magic page's "before +9" is off by 3–4 attack-roll levels at 99. Elite void +5% magic damage is in the pool.
- **A3:** salve (i) magic accuracy ×1.15, (ei) ×1.2 — both match the oracle. Salve (ei) with a smoke staff: the
  oracle adds the two accuracy bonuses; no wiki statement, the engine multiplies (accuracy roll differs, DPS < 0.1%).
- **A4 ranged order:** crystal armour, then salve, then one additive pool (imbued slayer helmet 15% + dragon hunter
  crossbow 25% + scorching bow 30% + Wilderness bow 50%), then twisted bow; each step floored.
- **A5:** Silverlight/Darklight +60% accuracy and damage (oracle agrees). Inactive Arclight is 60% per
  W(Demon_(attribute)); the oracle uses 70%.
- **A6:** the berserker necklace and obsidian set are one ×1.3 max-hit multiplier (W(Maximum_melee_hit) table). The
  oracle multiplies each damage roll by the necklace's 1.2 instead (same max hit ±1, DPS up to ~6% different).
- **A7:** leaf-bladed battleaxe ×1.175 after the slayer helmet, multiplicative (oracle agrees).
- **A8 elemental weakness accuracy:** the roll gains floor(unmodified roll × w%), **added after** every other
  accuracy multiplier (slayer helmet, salve, dragon hunter wand, tome of water, smoke staff) — the same shape as the
  damage bonus. Standard-book elemental spells only; not powered staves or Ancients (oracle agrees).
- **A9:** demonbane, dragonbane and keris multiply after the slayer helmet/salve, each floored (oracle agrees).
  Demonbane bonuses scale with the per-demon vulnerability (W(Demon_(attribute)) list, by name).
- **A10 twisted bow:** each term of the formula is an integer division truncated toward zero (Java `/`); matches the
  oracle at Magic 1 to 250 and the 350 cap inside CoX (`xerician`).
- **A11:** tormented demon shield not modelled (UNSUPPORTED.md).
- **A12:** dragon hunter wand accuracy multiplies with salve (i) and the imbued slayer helmet (oracle). The wiki item
  page says it does not stack with salve (i), but W(Dragonbane_weapons) flags that claim as doubtful; we follow the
  oracle.
- **A13:** Zeal not modelled.
- **Vampyres:** flail bonuses (Ivandis 1.2, blisterwood 1.25 + 5% accuracy), silver +10% vs tier 1, Efaritay's aid
  (+15% accuracy with silver, +10% damage to weapons that can harm the tier, half damage for regular weapons vs tier 2)
  as max-hit multipliers per W(Maximum_melee_hit) / W(Silver_weaponry). The oracle applies them per roll, gives a whip
  with Efaritay's aid nothing against tier 1, and reduces Silverlight against tier 2.
- **Damage reductions:** zogres/skogres/Slash Bash ÷4 (Crumble Undead ÷2); kraken/cave kraken ranged ÷7 with a floor
  of 1, after the successful-hit 0 → 1 (oracle; Mod Ash's "0 stays 0" would differ by one roll in max+1).
- **Immunities** (`DamageRules.canDamage`): leafy, vampyre tiers 2/3, flying (halberds excepted), demonbane spells on
  non-demons, and by name: kraken/cave kraken melee (the oracle allows melee on cave kraken; W(Cave_kraken) says it
  "cannot be used"), Zulrah melee (halberds excepted), Dusk ranged/magic, TzKal-Zuk and the Leviathan melee,
  Warriors' Guild cyclopes ranged/magic. An immune hit stays 0 even against negative flat armour (Dusk).
- **Probabilistic effects** use a per-roll outcome distribution: keris 1/51 ×3 roll, Sanguinesti life leech 1/5 +8.
