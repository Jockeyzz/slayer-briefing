# UI building blocks (RuneLite 1.13.9) and off-screen rendering

Researched 2026-12-08. Source read via `gh api` at the RuneLite tag `runelite-parent-1.13.9`
(tag object `fb148b67…` → commit **`ecc36fa08b827e0f88eec8ddf44f1030ab241ed6`**), the version the project
builds against. (master was `53b7a5ec927c2afd2d2ae9c43b369a86a0de23a1`, 2026-12-04, not used.) Constants were
checked with `javap -constants` against the jars in
`~/.gradle/caches/modules-2/files-2.1/net.runelite/{runelite-api,client}/1.13.9/`.
Paths below are under `runelite-client/src/main/java/net/runelite/client/`.

---

## 1. Overlay components (`ui/overlay/components/`)

| Class | Facts from source |
|---|---|
| `LayoutableRenderableEntity` | Interface: `getBounds()`, `setPreferredLocation(Point)`, `setPreferredSize(Dimension)`; extends `RenderableEntity` (`Dimension render(Graphics2D)`). |
| `PanelComponent` | Container. `getChildren()` list; setters `preferredSize` (default `STANDARD_WIDTH`=129 × 0), `backgroundColor` (default `STANDARD_BACKGROUND_COLOR` = `new Color(70,61,50,156)`), `orientation` (VERTICAL), `wrap`, `border` (4 px each side), `gap`. For VERTICAL without wrap it gives each child `preferredSize = (panelWidth - borders, 0)`. **It paints the background using the children size cached from the previous `render()` call** (`childDimensions`), so the first render after a content change has a background that's too small. In the game this is invisible (next frame fixes it); in a snapshot test, **render twice**. Verified: pass 0 returned 8×8, pass 1 returned 180×76. |
| `LineComponent` | `@Builder`: `left`, `right`, `leftColor`/`rightColor` (default WHITE), `leftFont`/`rightFont` (default: the Graphics font), `preferredSize`. Right text is right-aligned to `preferredSize.width`. If left+right don't fit, it word-wraps, giving the right column one third of the width. Widths use `Text.removeTags`, so `<col=...>` tags are stripped for measuring (and colour tags are supported by `TextComponent`, not verified here). |
| `TitleComponent` | `@Builder` `text`, `color`; centred title line. |
| `ImageComponent` | `new ImageComponent(BufferedImage)`; draws the image at its natural size; **ignores `setPreferredSize`** ("Just use image dimensions for now"). Returns `null` dimension if image is null — a null image inside a `SplitComponent` would NPE (`firstDimension.height`), so always pass a non-null placeholder. |
| `SplitComponent` | `@Builder` `first`, `second`, `orientation` (default VERTICAL), `gap`. Renders `first`, then gives `second` the remaining width/height. HORIZONTAL + ImageComponent first = "icon then text" row. |
| `ComponentOrientation` | Enum `HORIZONTAL`, `VERTICAL`. Name clashes with `java.awt.ComponentOrientation` if you `import java.awt.*` — import explicitly. |
| `ComponentConstants` | `STANDARD_BORDER=4`, `STANDARD_WIDTH=129`, `STANDARD_BACKGROUND_COLOR`. |

**How core does icon + multi-line rows.** `plugins/xptracker/XpInfoBoxOverlay.java` (an `OverlayPanel`):
inner `PanelComponent iconXpSplitPanel` with `setBackgroundColor(null)` and a small border; two
`LineComponent`s stacked by a VERTICAL `SplitComponent`; that split placed beside an `ImageComponent(icon)`
with a HORIZONTAL `SplitComponent` and `.gap(new Point(4, 0))`; then the inner panel is added to the
overlay's `panelComponent`. It also calls `graphics.setFont(FontManager.getRunescapeSmallFont())` inside
`render()` "so that the overlay isn't huge". We can copy this structure for rows like
`[poison icon] Poisons: yes`.

### `OverlayPanel` / `Overlay` (`ui/overlay/`)
- `OverlayPanel extends Overlay`, owns `protected final PanelComponent panelComponent`; `clearChildren`
  defaults to true (children are cleared after each render, so `render()` re-adds them every frame from the
  precomputed `TaskAdvice` — fits hard rule 7); `setResizable(true)` in its constructors; optional
  `dynamicFont` and `preferredColor`.
- `Overlay` priorities are floats now: `PRIORITY_LOW=0`, `PRIORITY_DEFAULT=0.25`, `PRIORITY_MED=0.5`,
  `PRIORITY_HIGH=0.75`, `PRIORITY_HIGHEST=1`. The `OverlayPriority` enum is `@Deprecated` ("use floating
  point overlay priorities instead").
- `OverlayPosition`: `DYNAMIC`, `TOP_LEFT`, `TOP_CENTER`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT`,
  `ABOVE_CHATBOX_RIGHT`, `CANVAS_TOP_RIGHT`, `TOOLTIP`; `DETACHED` is deprecated ("Use DYNAMIC and
  setMovable(true)"). `OverlayLayer`: `MANUAL`, `ABOVE_SCENE`, `UNDER_WIDGETS`, `ABOVE_WIDGETS`,
  `ALWAYS_ON_TOP`.
- Font the renderer sets before calling `render()` (`OverlayRenderer.safeRender`): DYNAMIC/DETACHED →
  `runeLiteConfig.dynamicOverlayFont()` (default `FontType.SMALL`); TOOLTIP → tooltip font; all anchored
  positions (TOP_LEFT etc.) → `interfaceFont()` (default `FontType.REGULAR`). So an anchored info panel
  uses the regular RuneScape font unless `render()` overrides it.

## 2. Side panel: `PluginPanel` + `NavigationButton` (`ui/`)

- `PluginPanel extends JPanel implements Activatable`. `PANEL_WIDTH=225`, `SCROLLBAR_WIDTH=17`,
  `BORDER_OFFSET=6`. Default constructor (`wrap=true`): 6 px empty border, `DynamicGridLayout(0, 1, 0, 3)`
  (one column, 3 px vgap), background `ColorScheme.DARK_GRAY_COLOR`, wrapped in a `JScrollPane` (no
  horizontal scrollbar) inside `getWrappedPanel()` whose preferred width is 225+17. `PluginPanel(false)`
  skips the wrapping (for panels that manage their own scrolling).
- `NavigationButton` is a Lombok `@Value @Builder`: `icon` (BufferedImage), `tooltip`, `onClick`, `panel`,
  `priority` (lower = higher in sidebar), `popup` (Map<String, Runnable>).
- Convention from `plugins/notes/NotesPlugin.java`: in `startUp()`
  `panel = injector.getInstance(...)`; `icon = ImageUtil.loadImageResource(getClass(), "notes_icon.png")`;
  `NavigationButton.builder().tooltip("Notes").icon(icon).priority(7).panel(panel).build()`;
  `clientToolbar.addNavigation(navButton)`; `clientToolbar.removeNavigation(navButton)` in `shutDown()`.
  Core's notes icon is 20×17 px (checked with `sips`).

## 3. `ColorScheme` (`ui/ColorScheme.java`)
`BRAND_ORANGE (220,138,0)`, `BRAND_ORANGE_TRANSPARENT`, `DARKER_GRAY_COLOR (30,30,30)`,
`DARK_GRAY_COLOR (40,40,40)`, `MEDIUM_GRAY_COLOR (77,77,77)`, `LIGHT_GRAY_COLOR (165,165,165)`,
`TEXT_COLOR (198,198,198)`, `CONTROL_COLOR`, `BORDER_COLOR (23,23,23)`, `DARKER_GRAY_HOVER_COLOR`,
`DARK_GRAY_HOVER_COLOR`, `PROGRESS_COMPLETE_COLOR (55,240,70)`, `PROGRESS_ERROR_COLOR (230,30,30)`,
`PROGRESS_INPROGRESS_COLOR (230,150,30)`, `GRAND_EXCHANGE_PRICE`, `GRAND_EXCHANGE_ALCH`,
`GRAND_EXCHANGE_LIMIT`, `SCROLL_TRACK_COLOR`.

## 4. `FontManager` (`ui/FontManager.java`)
Static getters `getRunescapeFont()`, `getRunescapeSmallFont()`, `getRunescapeBoldFont()`,
`getDefaultFont()`, `getDefaultBoldFont()`. All loaded in a **static initializer** from `runescape.ttf`,
`runescape_bold.ttf`, `runescape_small.ttf` (resources inside the client jar, `net/runelite/client/ui/`),
size 16. No `Client` needed. Side effects of the static init: registers fonts with the
`GraphicsEnvironment`, loads any custom fonts from `~/.runelite/fonts`, and calls
`RuneLite.FONTS_DIR.mkdirs()` where `RUNELITE_DIR = new File(System.getProperty("user.home"), ".runelite")`.
In the probe, `~/.runelite/fonts` and `~/.runelite/logs/client.log` were created under the overridden
`user.home`. **Tests must set `user.home` to a temp/build dir** (e.g. Gradle `test { systemProperty
'user.home', "$buildDir/test-home" }`) so they neither write to nor read custom fonts from the real
`~/.runelite`. Verified family names: "RuneScape Small", "RuneScape".

## 5. Icons

### Prayer sprites (cache sprites, need the client)
`net.runelite.api.gameval.SpriteID` (1.13.9) — confirmed with `javap -constants`:

| Constant | Value |
|---|---|
| `SpriteID.Prayeron.PROTECT_FROM_MAGIC` | 127 |
| `SpriteID.Prayeron.PROTECT_FROM_MISSILES` | 128 |
| `SpriteID.Prayeron.PROTECT_FROM_MELEE` | 129 |
| `SpriteID.Prayeroff.PROTECT_FROM_MAGIC_DISABLED` / `_MISSILES_DISABLED` / `_MELEE_DISABLED` | 147 / 148 / 149 |
| `SpriteID.HEADICONS_PRAYER` (archive of overhead icons, top-level constant) | 440 |

The legacy `net.runelite.api.SpriteID` (with `PRAYER_PROTECT_FROM_MELEE` = 129 etc.) is `@Deprecated` —
use the gameval one (RuneLite's guidelines). **But see `plugin-hub-rules.md`: prayer recommendations are not
allowed, so we should not show these icons as advice at all.** They are listed only so later steps know.

### Poison / venom
- Cache sprites (gameval): `SpriteID.Hitmark.HITSPLAT_GREEN_POISON` = 1360,
  `SpriteID.Hitmark.HITSPLAT_DARK_GREEN_VENOM` = 1632; HP orb fills `SpriteID.OrbFiller.HITPOINTS_POISON` =
  1061, `SpriteID.OrbFiller.HITPOINTS_VENOM` = 1102.
- **Bundled in the client jar, no `Client` needed:** `net.runelite.client.game.AlternateSprites.POISON_HEART`
  (`"1067-POISON.png"`), `VENOM_HEART` (`"1067-VENOM.png"`), `DISEASE_HEART`. Load with
  `ImageUtil.loadImageResource(AlternateSprites.class, AlternateSprites.POISON_HEART)`. Loaded fine in the
  probe (15×14 px). Preferred for the overlay because it also works in snapshot tests.

### Sprite loading API (`game/SpriteManager.java`)
`getSprite(archive, file)` asserts `client.isClientThread()` and returns `null` before the login screen;
`getSpriteAsync(archive, file, Consumer<BufferedImage>)` hops to the client thread; `addSpriteTo(JButton|JLabel, …)`
for Swing. Needs a running client — in tests, inject an interface and use bundled placeholders.

### Skill icons (`game/SkillIconManager.java`)
Public no-arg constructor; `getSkillImage(Skill, boolean small)` loads `/skill_icons_small/<skill>.png` or
`/skill_icons/<skill>.png` from the client jar via `ImageUtil.loadImageResource`. **No client needed** —
the probe built it with `new SkillIconManager()` (prayer small icon 16×16). In the plugin, inject it.

### Item images (`game/ItemManager.java`, `util/AsyncBufferedImage.java`)
`getImage(itemId[, quantity, stackable])` returns a cached `AsyncBufferedImage` (36×32,
`Constants.ITEM_SPRITE_WIDTH/HEIGHT`) that starts blank; `loadImage` queues `client.createItemSprite(...)`
on the client thread and fills it later (does nothing before `LOGIN_SCREEN`). Swing: use
`img.addTo(JLabel|JButton)` so the component repaints when loaded; or `onLoaded(Runnable)`. **Requires a
running client** — tests and snapshots need an image-provider seam with placeholder images.

---

## 6. Off-screen rendering (snapshot tests) — PROVEN

Throwaway probe: ``docs/research/samples/render-probe/RenderProbe.java.txt` (copied from the scratch dir; .txt so it is not compiled)`, compiled
with `javac --release 11` against the project's test runtime classpath (60 jars, obtained with a
scratch-dir Gradle `--init-script` that printed `sourceSets.test.runtimeClasspath`; **no project build files
were changed**). Run on macOS 27.0.1, OpenJDK 17.0.21, with `-Djava.awt.headless=true` and
`-Duser.home=<scratch>/home`.

What it did and what worked:
1. **Overlay:** a `PanelComponent` (preferred width 180) holding a `TitleComponent`, two `LineComponent`s
   and two HORIZONTAL `SplitComponent`s (`ImageComponent` + `LineComponent`), with
   `g.setFont(FontManager.getRunescapeSmallFont())` on a `BufferedImage(TYPE_INT_ARGB)`'s `Graphics2D`.
   Rendered twice (see PanelComponent caveat); output
   `docs/research/samples/render-probe/overlay.png`. I viewed it: the
   RuneScape small font, text shadows, the right-aligned green "Demonbane", the poison heart and the prayer
   skill icon all render correctly on the translucent brown panel background.
2. **PluginPanel:** on the EDT (`SwingUtilities.invokeAndWait`), an anonymous `PluginPanel` with JLabels
   (one with an `ImageIcon`) and a JButton; took `getWrappedPanel()`, `setSize(preferredWidth, 200)`, called
   `doLayout()` recursively over the component tree, then `printAll(g)` into a `BufferedImage`. Output
   `docs/research/samples/render-probe/panel-default-laf.png` (default Swing L&F) and
   `docs/research/samples/render-probe/panel-runelite-laf.png` after
   `net.runelite.client.ui.laf.RuneLiteLAF.setup()` (returned true, L&F name "RuneLite"). Both viewed:
   dark-grey panel, bold title, small-font lines, icon label; with RuneLiteLAF the button gets the client's
   flat dark style. Use `RuneLiteLAF.setup()` in snapshot tests so panels look like the client.
3. **Headless on macOS works.** `GraphicsEnvironment.isHeadless()` was true, fonts loaded, Swing
   components laid out and painted, no exceptions. A non-headless run also worked. Recommend
   `systemProperty 'java.awt.headless', 'true'` on the Gradle `test`/`snapshots` tasks (avoids a Dock icon
   and works in CI).

Caveats for step 14 (snapshots):
- Render `PanelComponent` twice per snapshot (background size lags one render).
- Overlays in the client get the font from `OverlayRenderer`; the test must set the same font the real
  position would get (regular for anchored positions unless `render()` sets small).
- Set `user.home` for the test JVM (FontManager/RuneLite static init creates `~/.runelite/fonts` and logs).
- Item images and cache sprites need a fake provider; core-jar icons (`SkillIconManager`,
  `AlternateSprites`) can be used directly.
- Text anti-aliasing: the probe set no rendering hints and output looked like the in-game bitmap font;
  the client's `OverlayRenderer` captures and restores hints but its defaults were not checked — unconfirmed
  whether snapshots match in-client pixel-for-pixel. Treat snapshots as visual review aids, not exact
  in-client replicas.
