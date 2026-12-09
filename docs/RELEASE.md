# Releasing Slayer Briefing

Everything here is for you to do. Nothing has been pushed or submitted on your behalf.

## 1. Try it before submitting (you or your friend)

The Plugin Hub has no test channel, and the normal RuneLite client cannot load a plugin from a file. A tester runs
the plugin from a clone of the repository in RuneLite's developer client:

1. Install JDK 11 or newer (for example [Eclipse Temurin](https://adoptium.net/temurin/releases/)) and git.
2. Clone the repository and open a terminal in it.
3. Jagex accounts only, once: follow RuneLite's [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts)
   so the developer client can log in.
4. Run `./gradlew run` (Windows: `gradlew.bat run`). A RuneLite window opens with the plugin loaded; log in as usual.
5. Work through [`MANUAL_TEST.md`](MANUAL_TEST.md). The checks not yet run in the game are items **20, 21, 24**
   (they need a new task) and the optional **26–33**; each item says what to look for.
   Report a failing item by its number, with the task name, and a screenshot if you can.

The developer client uses the normal `~/.runelite` settings folder, so other plugins' settings carry over.

## 2. Before you submit

- [ ] `runelite-plugin.properties`: `author=Jockeyzz`, `version=1.0.0`, display name, description and tags are
      right. Bump `version` for every later update.
- [ ] `LICENSE` is the Plugin Hub's BSD-2 template with "Copyright (c) 2026, Jockeyzz" (done).
- [ ] `icon.png` (48×72) at the repository root and the sidebar icon look right to you.
- [ ] `./gradlew clean build` passes on a fresh clone.
- [ ] Optional: your friend's in-client test (section 1) found nothing blocking.

## 3. Submit to the Plugin Hub

The steps follow the [plugin-hub README](https://github.com/runelite/plugin-hub#submitting-a-plugin):

1. Push this repository to GitHub as a **public** repository (for example `slayer-briefing`). Hub reviewers read every
   line of `src/main`, and the build ignores our `build.gradle` (`build=standard`).
2. Copy the full 40-character hash of the commit you want to publish: `git rev-parse HEAD`.
3. Fork [runelite/plugin-hub](https://github.com/runelite/plugin-hub) and add a file `plugins/slayer-briefing`
   (exactly this name; "slayer-companion" is taken) containing:

   ```
   repository=https://github.com/<your-github-name>/<repository>.git
   commit=<the 40-character hash>
   ```

4. Open a pull request with a short description of what the plugin does. CI builds the jar. A
   "RuneLite Plugin Hub Checks" status may ask for changes.
5. Reviewers may ask questions or for changes. Push fixes to your repository, then update `commit=` **in the same
   pull request**; don't open a new one.
6. For later updates, edit `commit=` in `plugins/slayer-briefing` with a new pull request.

Things reviewers have asked other slayer plugins about (see `docs/research/plugin-hub-rules.md`):

- Prayer advice. This plugin shows none. DPS uses assumed offensive prayers only when the user picks them, and labels
  them as assumptions.
- The licence text matching the hub template.
- Bundled data size. Our resources are about 7.5 MB uncompressed and the jar is about 1 MB, against a 10 MiB limit.

## Known limitations

See the README's [Limitations](../README.md#limitations). In short:

- Travel times are estimates, and some travel isn't modelled.
- DPS covers auto-attacks only.
- Threat facts describe one named monster per place.
- A few unlocks can't be read from the game and show as "?".

## Deliberately left out of v1

- **Prayer recommendations.** Jagex's guidelines forbid "which prayer to use in any combat situation".
- **Anything about boss mechanics** (attack counters, where to stand), for the same reason.
- **Prices and buying advice.** That would need runtime network calls, and the plugin works offline.
- **Special attacks, defence reduction, multi-target burst DPS, and a fight simulation** ("plugins that simulate
  content" are rejected by the hub).
- **Task skip/block advice and slayer point planning.**
- **Travel by canoe, magic carpet, Quetzal, spirit tree/glider, boat or sailing,** and the full Wilderness obelisk
  network.
- **Remaining location rows from the wiki's task pages** (listed in `tools/datagen/report.md`).
- **Ten tasks have no map spot for Shortest Path**, because the wiki gives no game coordinates for their entrances.
  These are Terror dogs, Warped creatures, Frost dragons, the Dagannoth Kings, KBD, Venenatis, Vet'ion, Zulrah,
  Barrows and the Maggot King.
