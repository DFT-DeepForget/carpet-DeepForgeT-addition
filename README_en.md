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
Periodically resends the full player inventory to the client using vanilla sync packets, fixing server/client inventory desync.

| Rule | Default | Description |
|---|---|---|
| `inventorySync` | `true` | Enable or disable |
| `inventorySyncInterval` | `100` | Ticks between resyncs, options `20` / `40` / `100` / `200` |

- Server-side only; works with vanilla clients (no client mod needed)
- By default one full inventory packet every 5 seconds per player, with just a cheap check on other ticks
- Carpet fake players have no client and are skipped (no wasted packets)

## Commands

- `/carpet` — shows the addon name/version and categories (`DFT`)
- `/carpet list dft` — list rules in the DFT category
- `/carpet fakePlayerJoinLeaveMessage true` / `false`
- `/carpet fakePlayerJoinLeaveMessageMode tooltip` / `inline`
- `/carpet inventorySync true` / `false`
- `/carpet inventorySyncInterval 100`

## Build

Requires JDK 25 (compiles to Java 21).

```sh
./gradlew build
```

Output: `build/libs/carpet-addon-0.3.1.jar`

## License

[GNU GPL v3.0](LICENSE) (GPL-3.0-only)
