# DPS effects not modelled

What the DPS engine (`DpsCalculator` + `effects.EffectModifierSource`) does **not** model, the items or monsters
affected, and how the gear optimiser and the advice treat them so nothing is silently over- or under-rated.
`EffectCoverageTest` fails if an effect tag in `equipment.json` is neither implemented nor listed in the first table
(it reads the `` `TAG` `` cells).

Implemented effects, with their formulas and sources, are documented in the Javadoc of each class in
`combat/effects/`.

## Effect tags not implemented

| Tag | Items | Why | Treatment |
|---|---|---|---|
| `SALAMANDER_SWAMP_LIZARD` | Swamp lizard | Salamanders attack with melee, ranged or magic from one weapon (`SALAMANDER` category) and scale with Magic for the magic style (dps-formulas.md §4.2); the core returns them as unsupported. | Optimiser: never pick (`isSupported()` is false). Not a slayer weapon in practice. |
| `SALAMANDER_ORANGE` | Orange salamander | as above | as above |
| `SALAMANDER_RED` | Red salamander | as above | as above |
| `SALAMANDER_BLACK` | Black salamander | as above | as above |
| `SALAMANDER_TECU` | Tecu salamander | as above | as above |
| `PURGING_STAFF` | Purging staff | Only doubles the Mark of Darkness bonuses of demonbane spells (https://oldschool.runescape.wiki/w/Demonbane_spells); the plugin assumes Mark of Darkness is not active, so it has no DPS effect. | Rated as the staff its stats make it, which is correct without Mark of Darkness. |

## Untagged items whose effect is missing

The data has no effect tag for these (only the families above are tagged). They are rated by their stats alone.

| Items | Missing effect (source) | Treatment |
|---|---|---|
| Enchanted bolts (e) — opal, jade, pearl, topaz, sapphire, emerald, ruby, diamond, dragonstone, onyx | Random bolt procs (https://oldschool.runescape.wiki/w/Enchanted_bolts). The osrs-dps-calc reference calculator counts them (Kandarin diary assumed). | Under-rated; same stats as the plain bolts, so the optimiser treats them as equal. |
| Burning claws | 5% demonbane accuracy and damage (https://oldschool.runescape.wiki/w/Demon_(attribute)) | Under-rated by at most 5% on demons; claws are rarely the best weapon. |
| Eclipse atlatl | Max hit uses the Strength level and melee strength bonus; accuracy stays ranged (https://oldschool.runescape.wiki/w/Eclipse_atlatl) | `DpsCalculator` returns it as unsupported ("max hit uses Strength"), so the optimiser never picks it. |
| Keris partisans | Kalphite bonus not documented on the wiki pages used for the data | Rated as plain stab weapons against kalphites (under-rated). |
| Blisterwood sickle, silver sickle (b), Rod of Ivandis, Wolfbane, other silver weapons | Silver weapon rules against vampyres (https://oldschool.runescape.wiki/w/Silver_weaponry) | `DamageRules` does not know they are silver: against tier 2/3 vampyres they count as unable to damage (never picked there); against tier 1 they lose the +10%. Flails and the Silverlight family are modelled. |
| Brutal arrows | Full damage against zogres and skogres (https://oldschool.runescape.wiki/w/Zogre) | Rated as quartered like other ammo: under-rated on the Zogres task. |
| Holy water | Usable against demons (https://oldschool.runescape.wiki/w/Demon_(attribute)) | Not a worn item; not rated. |

## Situations not modelled

| What | Affected | Treatment |
|---|---|---|
| Mark of Darkness (demonbane spells +40%/+25%, purging staff doubled) | Inferior/Superior/Dark Demonbane | Assumed off; only the base +20% accuracy is applied. Under-rated if the player uses it. |
| Special attacks | All | Not modelled; DPS is auto-attack only. |
| Charge (god spells), Ahrim's damned set, Castle Wars bracelet, Zeal prayer | God spells, Ahrim's set, Castle Wars | Not modelled (Charge needs a buff; Zeal is not in `Prayer`). Under-rated / not offered. |
| Elemental fragments, Forinthry surge, Soulreaper axe stacks, sunfire runes | Specific items/buffs | Not modelled; rated by stats (under-rated). |
| Blowpipe darts | Toxic/blazing blowpipe | The blowpipe uses only its own ranged strength; dart strength is not added. Under-rated; the optimiser must still offer the blowpipe when owned. |
| Manual casting with a non-magic weapon style | Spells | A spell is cast with style bonus 0 whatever the style. |
| Global 200 damage cap; Zulrah's 50 cap (hits above deal 45-50) | Very high hits; Zulrah | Not applied; slayer gear does not reach 200. Zulrah DPS slightly over-rated for big hits. |
| Multi-target (burst/barrage) DPS | Ancient AoE spells | DPS is per target: the extra targets hit by burst/barrage are not counted. |
| Defence reductions (DWH, BGS, Arclight/Emberlight special) | Bosses | Not modelled. |

## Monster-side rules not modelled

Found by comparing every monster against the osrs-dps-calc reference calculator (`MonsterSweepDpsTest`, which lists them
by key):

| Monster | Rule (source) | Treatment |
|---|---|---|
| Tormented demon | Fire shield (-20% damage from non-demonbane, non-abyssal weapons), shield-down bonus for slow weapons, defenceless windows (https://oldschool.runescape.wiki/w/Tormented_Demon, A11) | Over-rated for most weapons while the shield is up. The optimiser has no correct basis to rank against them beyond demonbane. |
| Vardorvis | Defence falls with his hitpoints (https://oldschool.runescape.wiki/w/Vardorvis) | Computed at full Defence: under-rated. |
| Abyssal Sire respiratory systems | Halberd/ranged/magic only, at least 50% of max hit, demonbane kills instantly (https://oldschool.runescape.wiki/w/Respiratory_system) | Not modelled; part of the Sire boss fight, not its DPS target. |
| Araxyte minions (acidic, mirrorback) | Crush or heavy ranged always max hit (https://oldschool.runescape.wiki/w/Acidic_Araxyte) | Not modelled; Araxxor fight minions. |
| Giant rat (Scurrius), Jal-MejJak | The reference calculator has special cases the wiki pages do not state | Not modelled. Not slayer DPS targets. |
| Cyclopes outside the Warriors' Guild | Every cyclops in the data is a Warriors' Guild one (immune to ranged and magic) | Modelled as immune; if later data adds other cyclopes, split the rule by version. |
| Verzik Vitur, ice demon magic defence using Defence | (https://oldschool.runescape.wiki/w/Magic) | Not modelled; not slayer targets. |
| Duke Sucellus and other demonbane vulnerabilities | Modelled for the demons listed on https://oldschool.runescape.wiki/w/Demon_(attribute) (by name). | — |

## Reference calculator differences where the engine follows the wiki

Recorded in `GoldenEffectsDpsTest.KNOWN`: inactive Arclight 60% (reference calculator 70%); flails, silver-vs-tier-1
and berserker necklace as max hit multipliers (reference calculator: per damage roll); Efaritay's aid +10% for any
weapon against tier 1 and full Silverlight damage against tier 2; Magic Dart's 0 → 1; salve (ei) and smoke staff
accuracy multiplied (reference calculator: added). In `MonsterSweepDpsTest`: cave kraken immune to melee; negative defence rolls clamped at 0.
