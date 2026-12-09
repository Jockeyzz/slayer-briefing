# Slayer task detection in RuneLite

Researched 2026-12-08.

## Sources read

- `runelite/runelite` at commit `53b7a5ec927c2afd2d2ae9c43b369a86a0de23a1` (master, 2026-12-04), sparse clone in
  `tools/oracle/.cache/runelite` (gitignored).
  - `runelite-client/src/main/java/net/runelite/client/plugins/slayer/SlayerPlugin.java` (851 lines)
  - `.../slayer/Task.java`, `SlayerPluginService.java`, `SlayerPluginServiceImpl.java`, `SlayerConfig.java`
- Our build target, from the Gradle cache:
  - `~/.gradle/caches/modules-2/files-2.1/net.runelite/runelite-api/1.13.9/d9bb608c.../runelite-api-1.13.9.jar`
  - `~/.gradle/caches/modules-2/files-2.1/net.runelite/client/1.13.9/d60bfb3b.../client-1.13.9.jar`
  - Checked with `javap -constants`. `javap -c` on 1.13.9's `SlayerPlugin` shows the same calls as master
  (`getDBRowsByValue` x3, `getDBTableField` x4, `getDBTableRows` x1, `invokeLater`), so the master logic below
  matches what we build against.

## How the core plugin reads the task (`SlayerPlugin#updateTask`, lines ~376-466)

1. `amount = client.getVarpValue(VarPlayerID.SLAYER_COUNT)`. If it is 0 or less, there is no task. If the plugin
   had a task before, it clears it ("Task complete").
2. `taskId = client.getVarpValue(VarPlayerID.SLAYER_TARGET)`.
3. **Name lookup goes through the game's DB tables, not an enum:**
   - **Boss task:** if `taskId == 98` (a magic number; the comment cites `[proc,helper_slayer_current_assignment]`), it calls
     `client.getDBRowsByValue(DBTableID.SlayerTaskSublist.ID, DBTableID.SlayerTaskSublist.COL_TASK_SUBTABLE_ID, 0,
     client.getVarbitValue(VarbitID.SLAYER_TARGET_BOSSID))`. Then
     `taskDBRow = (Integer) getDBTableField(row, SlayerTaskSublist.COL_TASK, 0)[0]`. So the sublist row points to a
     `SlayerTask` row.
   - **Otherwise:** it calls `getDBRowsByValue(DBTableID.SlayerTask.ID, DBTableID.SlayerTask.COL_ID, 0, taskId)` and uses the first row.
   - **Name:** `(String) getDBTableField(taskDBRow, DBTableID.SlayerTask.COL_NAME_UPPERCASE, 0)[0]`.
     The result is passed to `Task.getTask(name)`, which compares in lowercase against enum names such as "Aberrant spectres". The exact casing of the DB value is unconfirmed; compare case-insensitively.
   - If any lookup returns no rows, it returns early and keeps the old state.
4. **Area (Konar):** `areaId = getVarpValue(VarPlayerID.SLAYER_AREA)`. If it is above 0,
   `getDBRowsByValue(DBTableID.SlayerArea.ID, SlayerArea.COL_AREA_ID, 0, areaId)` is called, and the location is
   `(String) getDBTableField(row, SlayerArea.COL_AREA_NAME_IN_HELPER, 0)[0]`.
5. **Initial amount:** `getVarpValue(VarPlayerID.SLAYER_COUNT_ORIGINAL)`. If `getVarbitValue(VarbitID.SLAYER_MODIFIER_ID) == 2`,
   `SLAYER_MODIFIER_VALUE` is added or subtracted. The sign comes from `SLAYER_MODIFIER_NEGATIVE == 1`.
   What modifier id 2 means in game terms is not explained in the source (unconfirmed).
6. **Master / streak / points** (`addCounter`, lines ~694-707):
   - Points: `getVarbitValue(VarbitID.SLAYER_POINTS)`.
   - Master: `getVarbitValue(VarbitID.SLAYER_MASTER)`. The constants in the plugin are `KRYSTILIA_SLAYER_MASTER = 7`
     and `MORTIMER_SLAYER_MASTER = 10`. The source names no other master ids (unconfirmed; a DB/enum lookup would be needed).
   - Streak: for Krystilia, `VarbitID.SLAYER_WILDERNESS_TASKS_COMPLETED`. For Mortimer,
     `VarPlayerID.SLAYER_MORTIMER_TASKS_COMPLETED` (a **varp**). Otherwise, `VarbitID.SLAYER_TASKS_COMPLETED`.

## Events and login handling

- `onVarbitChanged`: if `varpId` is one of `SLAYER_COUNT`, `SLAYER_AREA`, `SLAYER_TARGET`, or `SLAYER_COUNT_ORIGINAL`, or `varbitId` is
  one of `SLAYER_TARGET_BOSSID`, `SLAYER_MODIFIER_ID`, `SLAYER_MODIFIER_VALUE`, or `SLAYER_MODIFIER_NEGATIVE`, it calls
  `clientThread.invokeLater(this::updateTask)`. The deferral is probably there so that several vars that change together
  are read once; the source gives no reason, so this is unconfirmed.
  Changes to points and streak only update the saved values and the infobox.
- Login: there is no wait loop. `onGameStateChanged` sets `loginFlag = true` on `HOPPING`, `LOGGING_IN`, or `CONNECTION_LOST`.
  Vars arrive as `VarbitChanged` events after login. That triggers `updateTask`, which treats the first sync as
  "sync", not "new task", while `loginFlag` is set. `onGameTick` clears `loginFlag`, so the first tick ends the login window.
- `startUp`: if the plugin is enabled while already `LOGGED_IN`, it sets `loginFlag` and calls `clientThread.invoke(this::updateTask)`.
  It also loads all `SlayerArea` names with `getDBTableRows(DBTableID.SlayerArea.ID)` inside a
  `clientThread.invoke` that returns `false` (meaning "retry") until the game state is at least `LOGIN_SCREEN`. **DB tables are cache
  data, so they can be read before login but not before the cache loads.**
- All DB and var reads happen on the client thread (from event handlers or `clientThread.invoke*`).

## Chat-message fallback

There is none for task detection. `onChatMessage` only matches "A superior foe has appeared..." to send a notification.
`onMenuOptionClicked` ("Check" on a slayer helm, ring, or gem) only re-shows the infobox. The `!task` chat command
shares the task with other players through RuneLite's chat-command API. Detection relies on varps and varbits only.

## Task name → NPCs

- `Task` is a **package-private** enum (`final class ...Task` in the 1.13.9 jar, no `public`), so hub plugins cannot use it.
  Each entry has a display name, an item id for the icon, optional `targetNames`, and an optional weakness threshold and item
  (e.g. `GARGOYLES(..., 9, ItemID.SLAYER_ROCK_HAMMER, "Dusk", "Dawn")`). `Task.getTask(name)` looks up the name in lowercase.
- Target matching (`isTarget`, `rebuildTargetNames`): each target name, plus the task name with a trailing "s" removed, becomes a
  case-insensitive whole-word regex. The regex is matched against `npc.getTransformedComposition().getName()`. The NPC must also have
  an "Attack" or "Pick" action. **There are no NPC ids; matching is by name only.** We should not copy this. Our
  task→monster mapping must come from the wiki ("Slayer task" pages) with the source recorded.

## Persistence and reuse

- The core plugin saves `taskName`, `amount`, `initialAmount`, `taskLocation`, `streak`, and `points` with
  `configManager.setRSProfileConfiguration("slayer", key, value)` (`SlayerConfig` keys). These values are only written if the core
  Slayer plugin is enabled, so we should not depend on them.
- `SlayerPluginService` (public interface, exposed with `getPublicModule()`) has `getTask()`, `getTaskLocation()`,
  `getInitialAmount()`, `getRemainingAmount()`, and `getTargets()`. Whether the Plugin Hub allows a `@PluginDependency(SlayerPlugin.class)`
  is **unconfirmed**. Reading the vars ourselves is simple and has no dependency, so that is the recommendation.

## Gameval constants to use (all confirmed in runelite-api-1.13.9.jar)

| Constant | Value | Kind |
|---|---|---|
| `VarPlayerID.SLAYER_COUNT` | 394 | varp, remaining |
| `VarPlayerID.SLAYER_TARGET` | 395 | varp, task id (`SlayerTask.COL_ID`) |
| `VarPlayerID.SLAYER_AREA` | 2096 | varp, area id (`SlayerArea.COL_AREA_ID`) |
| `VarPlayerID.SLAYER_COUNT_ORIGINAL` | 4258 | varp |
| `VarPlayerID.SLAYER_MORTIMER_TASKS_COMPLETED` | 5720 | varp |
| `VarbitID.SLAYER_MASTER` | 4067 | varbit |
| `VarbitID.SLAYER_POINTS` | 4068 | varbit |
| `VarbitID.SLAYER_TASKS_COMPLETED` | 4069 | varbit |
| `VarbitID.SLAYER_TARGET_BOSSID` | 4723 | varbit |
| `VarbitID.SLAYER_WILDERNESS_TASKS_COMPLETED` | 5617 | varbit |
| `VarbitID.SLAYER_MODIFIER_ID` / `_VALUE` / `_NEGATIVE` | 15776/15777/15778 | varbits |

DB tables (`net.runelite.api.gameval.DBTableID`, confirmed in the jar):

- `SlayerTask` (ID 113): `COL_ID`=0, `COL_MIN_COMLEVEL`=1, `COL_MIN_STAT_REQUIREMENT_ALL`=2, `_ANY`=3, `COL_REGIONS`=8,
  `COL_NAME_LOWERCASE`=9, `COL_NAME_UPPERCASE`=10, `COL_EXTENSION_MIN_MAX`=15, `COL_EXTENSION_ADDITIVE`=16,
  `COL_UNLOCK_WEIGHTING`=17, `COL_BLOCK_UNLOCK`=18, `COL_RESTRICTED_CONTENT`=19.
- `SlayerMasterTask` (114): `COL_MASTER_ID`, `COL_TASK`, `COL_WEIGHT`, `COL_MIN_AMOUNT`, `COL_MAX_AMOUNT`, `COL_AREAS`,
  `COL_TASK_UNLOCK`, `COL_MODIFIER`, `COL_SKILL_GUIDE_ICON`.
- `SlayerArea` (115): `COL_AREA_ID`=0, `COL_AREA_TEXT`=2, `COL_AREA_NAME_IN_HELPER`=3, `COL_AREA_HINT`=4, `COL_RESTRICTED_CONTENT`=8.
- `SlayerTaskSublist` (116): `COL_SUBTABLE_ID`=0, `COL_TASK_SUBTABLE_ID`=1, `COL_TASK`=4.
- `SlayerUnlock` (117) and `SlayerModifiers` (131) also exist (see `player-state.md`).

Client methods (confirmed in the 1.13.9 `Client`): `getDBRowsByValue(int table, int col, int tuple, Object value)`,
`getDBTableField(int row, int col, int tuple)` returns `Object[]`, and `getDBTableRows(int table)`. The javadoc says
`getDBRowsByValue` needs an index on that column. The core plugin only uses it on the columns listed above.

## Recommendations for our adapter

- Copy the approach, not the code: listen to `VarbitChanged` for the ids above, then `clientThread.invokeLater` a
  read that builds an immutable `TaskSnapshot(taskId, bossId, name, areaId, areaName, remaining, initial, master, points, streak)`.
- Key our data on the **task name from `COL_NAME_UPPERCASE`** (and/or `SLAYER_TARGET` id). The datagen step should record the
  wiki names so they can be joined. Treat boss id 98 and Konar areas as described above.
- Because `98` is a magic number in core, store it as a named constant with this file as the source.
