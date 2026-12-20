# carpet-DeepForgeT-addition

carpet-DeepForgeT-addition — a Carpet Mod addon template for Fabric on Minecraft 1.21.11. Mod id: `carpet-addon`.

Repository: https://github.com/DFT-DeepForget/carpet-DeepForgeT-addition

## Requirements

- Minecraft 1.21.11 (Fabric)
- Fabric Loader >= 0.19.3
- Fabric API
- [Carpet Mod](https://modrinth.com/mod/carpet) `1.21.11-1.4.194+v260107` or newer

## Build

```sh
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

The first build downloads Gradle, a JDK 25 toolchain, and dependencies — allow 5-15 minutes.

The deployable jar is `build/libs/carpet-addon-0.1.0.jar`.

## Install

Copy `build/libs/carpet-addon-0.1.0.jar` into your Fabric server's `mods/` directory (or your client's) and restart.
Carpet Mod must be installed as well.

## Usage

Settings are managed by Carpet under the manager id `carpetaddon`:

- `/carpetaddon` — list all rules of this addon
- `/carpetaddon <rule> <value>` — set a rule (runtime)
- `/carpetaddon hello` — example custom subcommand, prints `Hello from Carpet Addon!`
- `/carpetaddon setDefault <rule> <value>` / `/carpetaddon removeDefault <rule>` — edit `config/carpet/default_carpetaddon.conf`
- Per-world overrides live in `<world>/carpetaddon.conf`

Rules (`CarpetAddonSettings`):

| Rule | Type | Default | Options |
|---|---|---|---|
| `enableExampleFeature` | boolean | `true` | `true` / `false` |
| `exampleFeatureLimit` | int | `4` | `1`, `2`, `4`, `8` (strict) |
| `fakePlayerJoinLeaveMessage` | boolean | `true` | `true` / `false` |
| `fakePlayerJoinLeaveMessageMode` | enum | `tooltip` | `tooltip` (hover), `inline` (append to message) |

## Fake player join/leave messages

`fakePlayerJoinLeaveMessage` (default on) decorates the vanilla join/leave broadcasts
(`bot_sbj1加入了游戏` / `bot_sbj退出了游戏`) of Carpet fake players
(`carpet.patches.EntityPlayerMPFake`):

- `tooltip` mode (default): message text is unchanged; hovering the player name shows two lines —
  `假的` and `由 <summoner> 召唤` (English: `Fake` / `Summoned by <summoner>`).
- `inline` mode: appends `（假的，由 <summoner> 召唤）` to the message.

The summoner is captured from the `/player <name> spawn` command source (`CommandSourceStack`).
Player sources show their name, console/command-block sources show `服务器` (`Server`), and unknown
sources (shadow players, fake players created by other mods, players restored by other means) show `未知` (`Unknown`).
The mapping lives in memory only and is cleared when the game starts or the server closes.

Implementation: `FakePlayerMessages` + three mixins — `PlayerListFakeMessageMixin`
(`PlayerList.placeNewPlayer` broadcast redirect), `ServerGamePacketListenerLeaveMixin`
(`ServerGamePacketListenerImpl.removePlayerFromWorld` broadcast redirect) and `PlayerCommandMixin`
(`carpet.commands.PlayerCommand.spawn` summoner capture).

## Layout

- `src/main/java/com/example/carpetaddon/CarpetAddon.java` — mod entry point (`ModInitializer.onInitialize`, main entrypoint only; registers the extension via `CarpetServer.manageExtension(...)`, never via mixin)
- `src/main/java/com/example/carpetaddon/CarpetAddonExtension.java` — `carpet.CarpetExtension`: owns the `SettingsManager("carpetaddon")`, loads translations, registers commands
- `src/main/java/com/example/carpetaddon/CarpetAddonSettings.java` — `@Rule` settings class (two example rules)
- `src/main/java/com/example/carpetaddon/command/CarpetAddonCommand.java` — `/carpetaddon hello` subcommand
- `src/main/java/com/example/carpetaddon/mixin/ItemStackMixin.java` — no-op example mixin on `ItemStack#getCount`
- `src/main/java/com/example/carpetaddon/fakeplayer/FakePlayerMessages.java` — fake-player message decoration + summoner tracking
- `src/main/java/com/example/carpetaddon/mixin/PlayerListFakeMessageMixin.java` — decorates fake-player join broadcasts
- `src/main/java/com/example/carpetaddon/mixin/ServerGamePacketListenerLeaveMixin.java` — decorates fake-player leave broadcasts
- `src/main/java/com/example/carpetaddon/mixin/PlayerCommandMixin.java` — records the summoner of `/player <name> spawn`
- `src/main/resources/carpet-addon.mixins.json` — mixin config (`package: com.example.carpetaddon.mixin`, `compatibilityLevel: JAVA_21`, no refmap with loom 1.17.19)
- `src/main/resources/assets/carpet-addon/lang/{en_us,zh_cn}.json` — translations (key prefix = manager id `carpetaddon`, resource namespace = modid `carpet-addon`)
- `src/main/resources/fabric.mod.json` — mod metadata (`id`, `entrypoints`, `depends`)
- `build.gradle` — fabric-loom (1.17.19) + fabric-loader (0.19.3) + Fabric API build; bytecode release 21

## Renaming checklist (modid / manager id / package)

`carpet-addon` (modid) and `carpetaddon` (manager id) are different concepts — change each in sync:

1. `settings.gradle` `rootProject.name`; `gradle.properties` `version` / `group`; `build.gradle` `version` / `group`.
2. `fabric.mod.json`: `id`, `name`, `description`, `entrypoints.main`, `mixins` file name; rename `carpet-addon.mixins.json` to `<new-modid>.mixins.json` and its `package` if the Java package changes.
3. Java package/directories and all `package` / `import` statements; class names `CarpetAddon`, `CarpetAddonExtension`, `CarpetAddonSettings`, `CarpetAddonCommand`, `ItemStackMixin`.
4. `CarpetAddon.MOD_ID` — used for translation resource path `assets/<modid>/lang/<lang>.json` and `FabricLoader.getModContainer(...)`.
5. `CarpetAddonExtension.MANAGER_ID` — drives `/carpetaddon`, `<world>/carpetaddon.conf`, `config/carpet/default_carpetaddon.conf`, and every translation key prefix (`carpetaddon.*` in both lang files), plus `FANCY_NAME`.
6. Command literal `hello` (if renamed) and the mixin handler name `carpetaddon$onGetCount` (cosmetic).
7. Existing runtime config files (`carpetaddon.conf`, `default_carpetaddon.conf`) are not migrated automatically.

Note: `fabric.mod.json` uses `"minecraft": "~1.21.11"` (Carpet itself pins `1.21.11` exactly); consider tightening it to `"1.21.11"` if you inject into version-sensitive targets.
