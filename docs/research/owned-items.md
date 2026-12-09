# Reading the items a player owns

Researched 2026-12-08.

## Sources read

- `runelite/runelite` at commit `53b7a5ec927c2afd2d2ae9c43b369a86a0de23a1`, sparse clone in `tools/oracle/.cache/runelite`:
  - `runelite-api/.../api/Client.java` (`getItemContainer`), `api/events/ItemContainerChanged.java`, `api/InventoryID.java` (deprecated enum)
  - `runelite-client/.../client/plugins/bank/BankPlugin.java`, `plugins/runepouch/RunepouchOverlay.java`
  - `runelite-client/.../client/game/ItemManager.java` (`canonicalize`, lines 437-455), `game/ItemVariationMapping.java`
  - `runelite-client/.../client/config/ConfigManager.java` (RS profile, lines 244, 817-853, 931-968, 1498-1600),
    `config/RuneScapeProfileType.java`
- Hub plugin example: Bank Memory. The `runelite/plugin-hub` file `plugins/bank-memory` (latest commit touching it is `08b3b240`)
  points to `https://github.com/Lazyfaith/runelite-bank-memory-plugin.git` at commit `036fc3b672aeae93d73ec4bbcd713587d86eea32`.
  Files read: `BankMemoryPlugin.java`, `data/BankSave.java`, `data/AccountIdentifier.java`, `data/ConfigReaderWriter.java`.
- `runelite-api-1.13.9.jar` and `client-1.13.9.jar` from the Gradle cache, checked with `javap` (constants, signatures, `ItemVariationMapping.class` and
  `item_variations.json` present in the client jar).

## Containers and events

- `ItemContainerChanged` has `int containerId` and `ItemContainer itemContainer`.
- `client.getItemContainer(int id)` is `@Nullable`; the javadoc points to `net.runelite.api.gameval.InventoryID`.
  The old `net.runelite.api.InventoryID` enum is `@Deprecated`. Use the gameval ints.
- Gameval `InventoryID` constants (confirmed in the 1.13.9 jar): `INV`=93, `WORN`=94, `BANK`=95, `SEED_VAULT`=626,
  `LOOTING_BAG`=516, `TACKLE_BOX`=651, `INV_GROUP_TEMP`=659 (GIM group storage; the deprecated enum calls 659 `GROUP_STORAGE`,
  and `BankPlugin` uses it with `InterfaceID.SharedBank.ITEMS`), `FORESTRY_KIT`=814, `HUNTSMANS_KIT`=855,
  POH costume room: `POH_COSTUME_ROOM_ARMOUR_INV`=447, `_MAGIC_WARDROBE_INV`=446, `_CAPES_INV`=452,
  `_TREASURE_TRAIL_1/2/3_INV`=449-451, `_AME_INV`=448, `_HOLIDAY_ITEMS_INV`=453.
- **When bank data is available:** the bank container is only sent when the player opens the bank. Core `BankPlugin` acts on
  `ItemContainerChanged` with `containerId == InventoryID.BANK` and on `ScriptPostFired` for `ScriptID.BANKMAIN_FINISHBUILDING`.
  Bank Memory also saves only from `ItemContainerChanged(BANK)`. Whether `getItemContainer(BANK)` keeps returning the last
  contents after the bank closes in the same session is **unconfirmed** (not shown in source). Design for "bank known once
  opened this session, otherwise use the persisted copy".
- Inventory and worn containers are sent around login (unconfirmed exactly when; the core `WikiDpsManager` simply reads
  `client.getItemContainer(InventoryID.WORN)` on demand and handles null).
- The bank container includes placeholders and `ItemID.BANK_FILLER`. `BankPlugin` line ~602 skips `BANK_FILLER`, and Bank Memory skips
  placeholders (see below).

## Persisting per account

**Bank Memory** (hub plugin) does **not** use RS-profile config:
- It keys data by `AccountIdentifier.fromAccountHash(client.getAccountHash())`, which is `"accId#hash1#" + hash`, or null when the hash is `-1`.
- It saves with plain `configManager.setConfiguration(group, key, gson.toJson(data))` through a `ConfigWriter` Runnable (whether it runs off-thread is unconfirmed). The Gson comes from
  the injected `gson.newBuilder()`.
- `onItemContainerChanged(BANK)` starts a tick-debounced save. `BankSave.fromCurrentBank` maps each item with
  `itemManager.canonicalize(id)` and **drops items where the canonical id differs (placeholders)**.
- It also records `BankWorldType.forWorld(client.getWorldType())`, so banks on league and DMM worlds stay separate.

**RS-profile config** (what core plugins like Slayer, TimeTracking, ItemCharges, GrandExchange use):
- API (confirmed in `client-1.13.9.jar`): `setRSProfileConfiguration(group, key, T)`, `getRSProfileConfiguration(group, key)`,
  `getRSProfileConfiguration(group, key, Type)`, `unsetRSProfileConfiguration`, `getRSProfileKey()`, `getRSProfiles()`.
- A profile is identified by `(accountHash, RuneScapeProfileType)`. Types include STANDARD, BETA, QUEST_SPEEDRUNNING,
  DEADMAN, PVP_ARENA, and several leagues (see `RuneScapeProfileType`), so league and seasonal worlds automatically get separate storage.
- **When the key becomes available:** `rsProfileKey` is updated in `updateRSProfile()` on `AccountHashChanged` and
  `WorldChanged` events. That call uses `findRSProfile(..., create=false)`, so it only finds an existing profile.
  `findRSProfile` returns null when `accountHash == ACCOUNT_HASH_INVALID`. A new profile is created
  by `setRSProfileConfiguration` when the key is null (it needs a logged-in account hash, and it warns if there is no local player). ConfigManager
  itself calls it on `PlayerChanged` for the local player (to store the display name), so the profile exists from shortly after login.
  `getRSProfileConfiguration` returns null while the key is null. A `RuneScapeProfileChanged(previous, new)` event is posted
  each time the key changes; that is the right moment to (re)load persisted data.
- Values are serialised by ConfigManager. Large blobs (a whole bank) as a JSON string are what Bank Memory does with
  plain config. Size limits are unconfirmed.

**Recommendation:** store a compact `{canonicalItemId: qty}` JSON for the bank (and optionally the seed vault) under our
`slayercompanion` group through `setRSProfileConfiguration`. Reload on `RuneScapeProfileChanged` and save after `ItemContainerChanged(BANK)`
(debounced). This keeps data per account and per world type, at no extra cost.

## Canonicalisation

- `ItemManager#canonicalize(id)` (ItemManager.java:440-455):
  - if `comp.getNote() != -1`, it returns `comp.getLinkedNoteId()` (noted → unnoted);
  - else if `comp.getPlaceholderTemplateId() != -1`, it returns `comp.getPlaceholderId()` (placeholder → real item);
  - else it returns the id after applying a private `WORN_ITEMS` map (worn-variant ids → inventory id).
  It calls `client.getItemDefinition`. The client-thread requirement for that call is **unconfirmed** in the API javadoc. Call it on the
  client thread to be safe.
- To *exclude* placeholders (quantity 0 in the bank), use Bank Memory's rule: canonical id != raw id means placeholder. That rule also catches
  noted items; banks do not hold noted items, but inventories can, so for the inventory treat notes as owned.
- `ItemVariationMapping.map(id)` / `getVariations(id)` (static; loads `/item_variations.json` bundled in the client jar)
  collapse cosmetic and charge variants to a base id (the first id in each group). This is coarse: variants that differ in stats may share a
  group (unconfirmed per item). For gear choice, prefer exact ids plus our own data; use the mapping only as a hint.

## Other storages

| Storage | Readable? | How |
|---|---|---|
| Inventory, worn | yes, always | `INV`, `WORN` containers + `ItemContainerChanged` |
| Bank | when opened | `BANK` container; persist for later sessions |
| Seed vault | when opened | `SEED_VAULT`; core `BankPlugin` reads it (line 413/491) |
| GIM group storage | when opened | `INV_GROUP_TEMP` (659) |
| Rune pouch | yes, via varbits | `VarbitID.RUNE_POUCH_TYPE_1..6` and `RUNE_POUCH_QUANTITY_1..6`; the type is mapped to an item through `client.getEnum(EnumID.RUNEPOUCH_RUNE)` (`RunepouchOverlay.java` ~56-117; `EnumID.RUNEPOUCH_RUNE`=982 in the jar) |
| Looting bag | when opened/checked (unconfirmed) | `LOOTING_BAG` (516) container exists; no core plugin reads it |
| POH costume room | when that interface is open (unconfirmed) | `POH_COSTUME_ROOM_*_INV` ids exist; core only uses `InterfaceID.POH_COSTUMES_SIDE` for prices |
| Tackle box, forestry/huntsman kit | when opened (unconfirmed) | container ids above |

Not looked at: the STASH units, Bank Tags data, or Loot Tracker storage (Bank Memory was enough as the hub example).

## Decided (2026-12-08)

- Bank stored with RS-profile config, key `bank` in group `slayercompanion`, text format `1;<epoch millis>;<id>[:<qty>],...` (`items.BankCodec`). Sizes: maxed-main fixture 60 ids → 419 chars; a 2,000-id synthetic bank → 17,452 chars, encode+decode under 1 ms. Bank Memory stores larger JSON in plain config, so this size is in line with hub practice.
- Placeholders are dropped by quantity 0 (not by "canonical id differs"), `BANK_FILLER` is skipped, and ids are stored as `ItemManager#canonicalize` returns them; the stat-variant mapping is applied only when a snapshot is built.
- Rune pouch read from varbits via enum `RUNEPOUCH_RUNE`, as `RunepouchOverlay` does. Seed vault, looting bag, costume room, GIM storage: not read (not needed for combat gear advice so far).
