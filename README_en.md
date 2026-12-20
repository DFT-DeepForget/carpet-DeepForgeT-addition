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

All rules belong to the dedicated **FFT** category (`/carpetaddon list fft`).

### Fake player join/leave messages
Marks Carpet fake players' join/leave messages with "Fake" and "Summoned by ..." info.

| Rule | Default | Description |
|---|---|---|
| `fakePlayerJoinLeaveMessage` | `true` | Enable or disable |
| `fakePlayerJoinLeaveMessageMode` | `tooltip` | `tooltip`: show on hover over the name; `inline`: append to the message |

- The summoner is taken from the `/player <name> spawn` command source; console shows "Server", unknown shows "Unknown".
- Example rules: `enableExampleFeature` (`true`), `exampleFeatureLimit` (`4`, options `1/2/4/8`).

## Commands

- `/carpetaddon` — list and edit rules
- `/carpetaddon hello` — example command

## Build

Requires JDK 25 (compiles to Java 21).

```sh
./gradlew build
```

Output: `build/libs/carpet-addon-0.1.0.jar`

## License

[GNU GPL v3.0](LICENSE) (GPL-3.0-only)
