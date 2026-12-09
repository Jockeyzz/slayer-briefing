# UI design

Goal: a glance tells you what to do. The overlay is small and quiet; detail lives in the side panel.

## Principles

- **Minimal.** The overlay never exceeds six short lines. No borders inside it, no headings, no decoration.
- **Native.** Looks like it belongs in RuneLite: standard overlay background and padding, RuneScape small font, RuneLite's `ColorScheme` in the panel.
- **One accent.** White/light-grey text; one accent colour for the single most actionable thing (the recommended weapon/style). Red only for warnings.
- **Icons over words** where the game already has an icon: poison/venom, combat style, items. **Never prayer icons or any prayer suggestion** — Jagex's third-party rules forbid indicating "which prayer to use in any combat situation" (`docs/research/plugin-hub-rules.md`).
- **Honest.** Unknown data says "unknown". Stale bank data is flagged. Estimates are marked `~`.
- **Out of the way.** Movable and snappable like any RuneLite overlay; hides when there is no task; every line can be turned off.

## Overlay

Width about 170–190 px. Sketch:

```
Abyssal demons                 142
Catacombs of Kourend  ~0:45
  Xeric's talisman → Xeric's Heart
Attacks  Stab (melee)   [no-poison]
Weak  Stab
Use   Abyssal whip · Melee
```

| Line | Content                                                         | Notes                                             |
|------|-----------------------------------------------------------------|---------------------------------------------------|
| 1    | Task name, remaining count right-aligned                        | always                                            |
| 2    | Best location, estimated travel time                            | Konar: the assigned area                          |
| 3    | Route in a few words                                            | dimmer colour; truncated with ellipsis            |
| 4    | Attack style(s) as plain fact; poison/venom icon if applicable  | no prayer icon or advice, bosses included        |
| 5    | Weakness (defensive weak spot and/or elemental weakness)        | omitted if none meaningful                        |

Lines 4 and 5 put an icon in front of each style: the combat options tab's icons for stab, slash and crush (a stab
sword's Stab, a slash sword's Slash, a mace's Pound; game sprites `SpriteID.Combaticons`, loaded from the cache — the
Attack skill icon stands in until they arrive and in snapshots), the Attack skill icon for plain "Melee", the
Ranged and Magic skill icons (RuneLite `SkillIconManager`, bundled), and the rune picture for an elemental weakness
(Fire/Water/Earth/Air rune, `ItemManager`, arrives once the cache is loaded). Names sharing an icon are grouped
behind one icon ("[bow] Ranged (light), Ranged (heavy)"). Mixed or special wiki styles ("Magical melee", "Dragonfire",
"Typeless") get no icon: any icon would claim a type the wiki does not state. When a list is too wide, the words of
the last groups are dropped first (icons stay); only if the icons alone do not fit is the plain text shortened.
| 6    | Recommended weapon and style, accent colour                     | from owned items                                  |

States to design and snapshot: normal; long names (truncation); multi-style monster; poisonous; no meaningful weakness; bank never scanned (hint line "Open your bank once"); mandatory item missing (red warning line replaces line 6); unknown task; no task (hidden).

## Side panel

One scrolling column, RuneLite `PluginPanel`, sections separated by spacing rather than boxes.

0. **Show overlay** — a check box at the very top, always shown: the quick on/off for the overlay. It writes the
   `showOverlay` config item, so it and the config stay in step.

1. **Header** — task name, remaining, slayer master; small facts row (monster combat level, "Slayer req." level the task needs, assigned amount).
2. **Threat** — attack styles, poison/venom, max hit, as plain wiki facts. No prayer suggestion. Boss tasks show the same static facts, and nothing from Jagex's boss list (no attack prediction, phase/mechanic timers, counters or where-to-stand hints).
3. **Weakness** — defence breakdown as a compact bar/row set; elemental weakness.
4. **Recommended gear** — style tabs (Melee / Ranged / Magic), best one preselected and marked. Equipment-screen layout grid of item icons (head, cape, neck, ammo, weapon, body, shield, legs, hands, feet, ring); tooltips with item name and why it was picked. Below: DPS, max hit, accuracy, and the assumptions used (potion, prayer).
5. **Inventory** — icon list: mandatory items first, then teleport for the route, antipoison if needed, food/prayer-potion guidance (supplies only, never which prayer to use), optional extras (cannon, runes for bursting) unless ironman mode hides them.
6. **Location** — best location with full route and requirements; a small **Show path** button (Shortest Path
   integration; hidden when the option is off or no spot is mapped; its tooltip says it needs the Shortest Path
   plugin, which cannot be detected reliably); other reachable locations collapsed beneath; unreachable ones listed
   with what is missing.
7. **Footer** — "Bank last scanned …", data version.

States: no task; bank never scanned (prominent, friendly prompt at top); computing; unknown task.

## Review checklist (used when looking at snapshots)

- Readable at a glance at normal game size? Nothing clipped or overlapping?
- Alignment consistent, spacing even, no orphaned labels?
- Exactly one accent element in the overlay?
- Would it still look right with the longest task, location and item names in the data?
- Does anything shown lack a source in `TaskAdvice`?
