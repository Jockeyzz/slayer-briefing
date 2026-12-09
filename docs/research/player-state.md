# Player state: skills, quests, diaries, spellbook, account type, slayer unlocks

Researched 2026-12-08.

## Sources read

- `runelite/runelite` at commit `53b7a5ec927c2afd2d2ae9c43b369a86a0de23a1`, sparse clone in `tools/oracle/.cache/runelite`:
  - `runelite-api/.../api/Client.java` (skill getters lines 88-102, `getAccountType` 207-214, `runScript` 1605-1615)
  - `api/Quest.java` (`getState`, lines 262-274), `api/QuestState.java`, `api/ScriptID.java:137`, `api/events/StatChanged.java`,
    `api/vars/AccountType.java`, `api/Varbits.java` (deprecated; javadoc for `ACCOUNT_TYPE` lines 583-594)
  - Core usages: `plugins/hiscore/HiscorePlugin.java:277`, `plugins/grounditems/GroundItemsPlugin.java:768`,
    `plugins/dailytaskindicators/DailyTasksPlugin.java`, `plugins/spellbook/SpellbookPlugin.java:231`,
    `plugins/wiki/WikiDpsManager.java:304-337`, `plugins/achievementdiary/QuestRequirement.java:59`,
    `plugins/kourendlibrary/KourendLibraryPlugin.java:311`, `plugins/cluescrolls/clues/CoordinateClue.java:1159-1180`
- `runelite-api-1.13.9.jar` from the Gradle cache: `javap -constants` on `gameval.VarbitID` (13,934 lines; 213 contain "SLAYER"),
  `gameval.VarPlayerID`, `gameval.DBTableID$*`, `EnumID`, `ScriptID`, and `Client`.

## Skills

- `client.getRealSkillLevel(Skill)` returns the real level. `client.getBoostedSkillLevel(Skill)` returns the current modified level. Array forms
  `getRealSkillLevels()` and `getBoostedSkillLevels()` also exist (all confirmed in the 1.13.9 `Client`).
- `StatChanged` (`@Value`) has `skill`, `xp`, `level`, and `boostedLevel`. The javadoc says it fires when "the experience, level, or boosted level"
  changes. Whether `level` is the real level is implied but not written in the javadoc (treat it as real; unconfirmed).
- Core `WikiDpsManager` uses `getRealSkillLevel` for the stats it sends to the wiki DPS calculator (atk, def, hp, magic, mining,
  prayer, ranged, str). Our DPS should take real levels plus a separate boost option.
- Slayer level: `Skill.SLAYER` with the same calls. Thread requirement: the javadoc says nothing. Read on the client thread (rule 7).

## Quests

- `Quest#getState(Client)` calls `client.runScript(ScriptID.QUEST_STATUS_GET /* 4029 */, id)` and reads `getIntStack()[0]`:
  2 means `FINISHED`, 1 means `NOT_STARTED`, anything else means `IN_PROGRESS`.
- `Client#runScript` javadoc: **"must be ran on the client thread and is not reentrant"**. So call it only from a
  `clientThread.invoke*` callback or an event handler. Do not call it from inside a script callback (`ScriptCallbackEvent`,
  `ScriptPreFired`).
- Core calls it from regular handlers (e.g. `KourendLibraryPlugin` in its tick logic, `AgilityShortcut`, `WorldMapPlugin`).
- There is no quest-changed event in what was read. Re-check quest states on demand (e.g. when a task changes, or on
  `VarbitChanged` debounced). This is our own design choice.
- `DBTableID.Quest` (ID 0) exists with `COL_DISPLAYNAME`, `COL_REQUIREMENT_STATS`, `COL_REQUIREMENT_QUESTS`, and more, if quest
  requirements are ever needed from the cache.

## Achievement diaries

- There is no enum. There is one gameval varbit per region and tier, named `<REGION>_DIARY_<TIER>_COMPLETE`. The value is 1 when complete.
  Core uses this pattern (e.g. `DailyTasksPlugin`, `Courses.java:54`, `WikiDpsManager:335` uses `KANDARIN_DIARY_HARD_COMPLETE`).
- Present in the 1.13.9 jar: ARDOUGNE (4458-4461), FALADOR (4462-4465), WILDERNESS (4466-4469), WESTERN (4471-4474),
  KANDARIN (4475-4478), VARROCK (4479-4482), DESERT (4483-4486), MORYTANIA (4487-4490), FREMENNIK (4491-4494),
  LUMBRIDGE (4495-4498), KOUREND (7925-7928), each with EASY/MEDIUM/HARD/ELITE.
- **Karamja is the odd one out:** only `KARAMJA_DIARY_ELITE_COMPLETE` (4566) has that name. Easy, medium, and hard are
  `ATJUN_EASY_DONE` (3578), `ATJUN_MED_DONE` (3599), and `ATJUN_HARD_DONE` (3611). Which values mean "complete" for the
  ATJUN varbits is **unconfirmed** (no core usage found); check with the wiki or the cache before using them.
- Thread: varbit reads are done on the client thread throughout core; do the same.

## Spellbook

- `VarbitID.SPELLBOOK` = 4070. `SpellbookPlugin` maps it with `client.getEnum(EnumID.SPELLBOOKS_SUB).getIntValue(value)`
  (`EnumID.SPELLBOOKS_SUB` = 5280 in the jar). The value → book mapping (standard/ancient/lunar/arceuus) is **not written
  in the source that was read** (unconfirmed; get it from the wiki or the cache enum).

## Account type / ironman

- `Client#getAccountType()` is **`@Deprecated`** ("see Varbits#ACCOUNT_TYPE"), and the `AccountType` enum itself is `@Deprecated`.
- Current approach: `client.getVarbitValue(VarbitID.IRONMAN)` (= 1777, which is the same id as deprecated `Varbits.ACCOUNT_TYPE`). Core uses it in
  `HiscorePlugin`, `GroundItemsPlugin`, `DailyTasksPlugin`, and `ChatCommandsPlugin`. Values come from the `Varbits.ACCOUNT_TYPE`
  javadoc: 0 normal, 1 ironman, 2 ultimate, 3 hardcore, 4 group ironman, 5 hardcore group ironman, 6 unranked group ironman.
  `HiscorePlugin` confirms 1/2/3, and `DailyTasksPlugin` treats 2 as UIM.
- Other related varbits exist (`IRONMAN_DOWNGRADETYPE` 1775, etc.); we do not need them.
- World type (league, DMM, etc.) comes from `client.getWorldType()` (an `EnumSet<WorldType>`).

## Slayer unlocks / rewards

- Named gameval varbits (confirmed in the 1.13.9 jar), for example:
  - Unlocks: `SLAYER_UNLOCK_SUPERIORMOBS` 5358, `SLAYER_UNLOCK_BOSSES` 4724, `SLAYER_UNLOCK_REDDRAGONS` 2462,
    `SLAYER_UNLOCK_MITHRILDRAGONS` 4094, `SLAYER_UNLOCK_AVIANSIES` 4095, `SLAYER_UNLOCK_TZHAAR` 4691, `SLAYER_UNLOCK_LIZARDMEN` 4996,
    `SLAYER_UNLOCK_BASILISK` 9456, `SLAYER_UNLOCK_VAMPYRES` 10388, `SLAYER_UNLOCK_WARPED_CREATURES` 15286,
    `SLAYER_UNLOCK_GRYPHONS` 19604, `SLAYER_UNLOCK_AQUANITES` 19605, `SLAYER_UNLOCK_FOSSILWYVERNBLOCK` 240,
    `SLAYER_UNLOCK_GROTESQUEKILLS` 6485, `SLAYER_UNLOCK_WILDY_EXTRATASKS` 13636, `SLAYER_UNLOCK_STORAGE` 12442.
  - Equipment: `SLAYER_HELM_UNLOCKED` 3202, `SLAYER_RING_UNLOCKED` 3207, `SLAYER_AMMO_UNLOCKED` 3208 (what "ammo" means,
    e.g. Broader fletching, is **unconfirmed**), `SLAYER_UNLOCK_HELM_*` recolours.
  - Auto-kill toggles: `SLAYER_AUTOKILL_GARGOYLES` 4027, `_ROCKSLUGS` 4028, `_DESERTLIZARDS` 4029, `_ZYGOMITES` 4030.
    These matter for advice: they decide whether the finishing item is needed in the inventory.
  - Extensions: `SLAYER_LONGER_*` (e.g. `SLAYER_LONGER_ABYSSALDEMONS` 4090).
  - Blocks: `SLAYER_BLOCKED_<MASTER>_<1..6>` and `_DIARY`.
- No varbit name contains "BROAD"; the search came back empty. A Broader fletching flag, if there is one, is unnamed (unconfirmed).
- Raw reward varps: `VarPlayerID.SLAYER_REWARDS_UNLOCKS` (1076), `SLAYER_REWARDS_UNLOCKS1` (1344), `SLAYER_REWARDS_BLOCKED*`.
- **Cache table for unlocks:** `DBTableID.SlayerUnlock` (117) has `COL_BIT`, `COL_COST`, `COL_ICON`, `COL_NAME`, `COL_DESCRIPTION`,
  `COL_REFUNDABLE`, `COL_LIST_POSITION`, and `COL_RELATED_TASK`. This would let us resolve unlocks by name at runtime. How `COL_BIT`
  maps to a varp or varbit is **unconfirmed**. Check it in the cache or with the dev tools var inspector before relying on it.
  `DBTableID.SlayerModifiers` (131: `COL_ID`, `COL_NAME`, `COL_DESCRIPTION`, `COL_REQUIREMENT`, `COL_SPRITE`) probably
  describes `SLAYER_MODIFIER_ID` (unconfirmed).

## Thread summary

| Read | Thread |
|---|---|
| varps/varbits, skill levels, item containers, DB table rows, `getEnum` | client thread (core reads them in event handlers or `clientThread.invoke*`; the javadoc is silent) |
| `Quest#getState` / `runScript` | client thread, **required by javadoc**, not reentrant |
| `ConfigManager` get/set (RS profile) | any thread is used by core in practice; ConfigManager's internal locking was not checked (unconfirmed) |

## Resolved (2026-12-08, cache `abextm/osrs-cache` 2026-12-01-rev243: `var_bits/`, `enums/`, `rs2asm/`, `dbrow/`)

- **Spellbook:** enum 5280 (`SPELLBOOKS_SUB`) maps varbit values 0-3 to enums 5281-5284, whose defaults are spell lists 1982-1985. Their home-teleport spells (item param 601) are Lumbridge, Edgeville, Lunar and Arceuus Home Teleport → 0 standard, 1 ancient, 2 lunar, 3 arceuus.
- **Karamja diary:** script 56 (diary completion status) returns "complete" for Karamja only when `ATJUN_EASY_DONE`, `ATJUN_MED_DONE` and `ATJUN_HARD_DONE` are each 2 and `KARAMJA_DIARY_ELITE_COMPLETE` is 1; the other regions sum four `*_COMPLETE` varbits to 4. So a tier's ATJUN varbit is 2 when done (per-tier meaning inferred from the all-tiers check).
- **SlayerUnlock `COL_BIT`:** bit n is varp `[1076, 1344, 5587][n / 32]` bit `n % 32` (`SLAYER_REWARDS_UNLOCKS`, `_UNLOCKS1`, `_UNLOCKS2`). All 64 rows with bit < 64 match the single-bit varbit of the same meaning (e.g. Seeing Red bit 34 = varp 1344 bit 2 = `SLAYER_UNLOCK_REDDRAGONS`; Broader Fletching bit 7 = `SLAYER_AMMO_UNLOCKED`); bits 64-66 match `slayer_rewards_unlocks2` varbits (65 "I see Dragons" = `slayer_unlock_longer_frost_dragons`). 67 rows in rev243.
- Autokill rows ("Gargoyle Smasher" etc., bits 0-3) are the same bits as `SLAYER_AUTOKILL_*`; whether that bit means "bought" or "bought and toggled on" is not settled by the cache.
