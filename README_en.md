# carpet-DeepForgeT-addition (DFT)

[中文](README.md) | **English**

A Carpet Mod addon for Minecraft 1.21.11 (Fabric). Mod id: `carpet-addon`, short name DFT.

## Requirements

| Name | Type | Link |
|---|---|---|
| Carpet Mod | Required | [GitHub](https://github.com/gnembon/fabric-carpet) / [Modrinth](https://modrinth.com/mod/carpet) |
| Fabric API | Required | [Modrinth](https://modrinth.com/mod/fabric-api) |

- Minecraft 1.21.11 · Fabric Loader ≥ 0.19.3

## Features

Rules are registered into Carpet's main settings manager: `/carpet` shows the addon name and version, and the rules belong to the dedicated **DFT** category (`/carpet list dft`).

### Fake player join/leave messages
Marks Carpet fake players' join/leave messages with "Fake" and "Summoned by ..." info.

| Rule | Default | Description |
|---|---|---|
| `fakePlayerJoinLeaveMessage` | `true` | Enable or disable |
| `fakePlayerJoinLeaveMessageMode` | `tooltip` | `tooltip`: show on hover over the name; `inline`: append to the message |

- The summoner is taken from the command source that spawned the fake player (player / console / command block); console shows "Server", unknown shows "Unknown".
- Summoner records are saved to `carpetaddon-summoners.json` in the world folder, so they survive server restarts.

### Inventory sync
Resyncs the current menu immediately after container actions and periodically resends the player inventory using vanilla sync packets, fixing server/client inventory desync.

| Rule | Default | Description |
|---|---|---|
| `inventorySync` | `true` | Enable or disable |
| `inventorySyncInterval` | `100` | Ticks between resyncs, options `20` / `40` / `100` / `200` |
| `inventorySyncAsync` | `true` | Send periodic fallback sync packets from a background thread |

- Server-side only; works with vanilla clients (no client mod needed)
- Immediate resync after clicking/closing containers, recipe placement, creative slot edits, etc. (merged to one per tick)
- Periodic fallback resync of the inventory and any open container every 5 seconds by default
- `inventorySyncAsync` (default on): periodic fallback sends are dispatched on a dedicated background thread; snapshots are still taken on the main thread and immediate syncs stay on the main thread (avoids packet reordering)
- Carpet fake players have no client and are skipped (no wasted packets)

### QuickCraft easy place entities
Lets clients running [QuickCraft](https://modrinth.com/mod/quickcraft-yiyihehe) right-click to place entities from a Litematica projection (mobs, armor stands, minecarts, boats, item entities, ...). Ported from `quickCraftEasyPlaceEntities` in [Carpet-FGA-Addition](https://github.com/halfkite/Carpet-FGA-Addition).

| Rule | Default | Description |
|---|---|---|
| `quickCraftEasyPlaceEntities` | `false` | Enable or disable |

- Client needs QuickCraft (projections also need Litematica and MaLiLib); the server only needs this addon, and vanilla clients keep working
- Channels: `quickcraft:entity_place_hello` / `entity_place_request` (client → server), `entity_place_capability` / `entity_place_result` (server → client), `PROTOCOL_VERSION = 2`
- The client only submits candidate NBT; all authority stays on the server: reach (`entityInteractionRange`, capped at 64), dimension, loaded chunk, `mayInteract` permission, entity type existence, NBT size cap 256 KB, entity tree depth 8 / size 16, speed cap 4
- Session token is regenerated on every hello and bound to the player UUID; nonces are single-use with the last 64 remembered; requests are at least 2 ticks apart
- Root `UUID` / `Pos` / `Motion` / `Rotation` / `Dimension` / `Passengers` / `Leash` / `Owner` / `Attributes` / `ActiveEffects` / `Invulnerable` / `NoAI` / `Command` are stripped from the client NBT, as are `Fuse` for TNT minecarts and creepers, `Fuel` for furnace minecarts, and `Age` / `PickupDelay` for item entities
- Materials are recomputed from the entity NBT against the player's inventory and merged by item; container vehicles are checked against their real capacity (hopper minecart 5, chest minecart / chest boat 27, llama `Strength × 3`, donkey / mule 15); snow golem, iron golem, copper golem and wither use construction materials; creative players with `creativeMaterialBypass` consume nothing
- Collision, world border, attachment validity and failed entity addition never report success; if the inventory was already charged and adding the entity fails, the pre-charge snapshot is restored
- Sessions are dropped when a player disconnects and cleared when the server stops

### QuickCraft auto craft
Lets clients ask the server to craft missing materials (boats, chest boats, bamboo rafts, minecarts, ...) using vanilla crafting-table recipes, for use together with easy place entities and the printer. **This feature requires a server running this addon with the rule enabled**: the client only sends requests after receiving a capability packet with `enabled=true`.

| Rule | Default | Description |
|---|---|---|
| `quickCraftAutoCraft` | `false` | Enable the auto craft endpoint |
| `quickCraftAutoCraftWhitelist` | `[boat, raft, minecart]` | Whitelist: entries may be `*` (everything), a full item id (`minecraft:oak_boat`) or a keyword matched against the whole item path or its `_suffix` (no substring match) |

- Channels: `carpet-addon:craft_hello` / `craft_request` (client → server), `craft_capability` / `craft_result` / `craft_missing` (server → client), `PROTOCOL_VERSION = 2`
- The client only states the item and how many crafts (`count`, capped at 64 per request); the server re-resolves the recipe through the `RecipeManager`, validates and consumes the ingredients from the inventory
- Only vanilla shaped/shapeless crafting-table recipes (`ShapedRecipe` / `ShapelessRecipe`) are accepted; recipes with crafting remainders (milk buckets, ...) are rejected to avoid item loss
- Insufficient ingredients return `NO_MATERIAL`, no recipe returns `NO_RECIPE`, items outside the whitelist return `NOT_ALLOWED`; a nonce can only be used once within the replay window (the last 64 nonces are remembered; older ones are treated as fresh) and requests are at least 2 ticks apart
- On `NO_MATERIAL` the server first sends `craft_missing` (nonce + candidate item ids of the missing ingredients); a client with quick shulker enabled can pull those ingredients out of shulker boxes and retry the craft
- Session tokens work like easy place entities: regenerated on every hello, bound to the player UUID, cleaned up on disconnect and server stop

## Commands

- `/carpet` — shows the addon name/version and categories (`DFT`)
- `/carpet list dft` — list rules in the DFT category
- `/carpet fakePlayerJoinLeaveMessage true` / `false`
- `/carpet fakePlayerJoinLeaveMessageMode tooltip` / `inline`
- `/carpet inventorySync true` / `false`
- `/carpet inventorySyncInterval 100`
- `/carpet inventorySyncAsync true` / `false`
- `/carpet quickCraftEasyPlaceEntities true` / `false`
- `/carpet quickCraftAutoCraft true` / `false`
- `/carpet quickCraftAutoCraftWhitelist [boat, raft, minecart]` / `*`

## Build

Requires JDK 25 (compiles to Java 21).

```sh
./gradlew build
```

Output: `build/libs/DFT-0.6.0-beta.1.jar` (the mod id stays `carpet-addon`)

Versioning: builds that have not been verified in a live multiplayer test carry a `-beta.N` pre-release suffix and are published as GitHub pre-releases; only tested builds get a stable version number.

## License

[MIT + NO CLAUDE License (MITNC-1.0)](LICENSE) (SPDX: `LicenseRef-MITNC-1.0`)

MIT-style permissive terms, with an explicit exclusion for Anthropic, PBC and its affiliates (no rights granted to them; text-and-data-mining opt-out included). See [the-shop/mitnc](https://github.com/the-shop/mitnc).

The easy place entity protocol and implementation are ported from [Carpet-FGA-Addition](https://github.com/halfkite/Carpet-FGA-Addition) (MIT License, Copyright (c) 2026 halfkite)
and [QuickCraft](https://github.com/qk-yiyihehe/quickcraft) (MIT License).
