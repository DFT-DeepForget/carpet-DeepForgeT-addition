# carpet-DeepForgeT-addition (DFT)

**中文** | [English](README_en.md)

Carpet Mod 附属模组，适用于 Minecraft 1.21.11（Fabric）。模组 id：`carpet-addon`，简称 DFT。

## 前置

| 名称 | 类型 | 链接 |
|---|---|---|
| Carpet Mod | 必须 | [GitHub](https://github.com/gnembon/fabric-carpet) / [Modrinth](https://modrinth.com/mod/carpet) |
| Fabric API | 必须 | [Modrinth](https://modrinth.com/mod/fabric-api) |

- Minecraft 1.21.11 · Fabric Loader ≥ 0.19.3

## 功能

所有规则归入独立分类 **FFT**（`/carpetaddon list fft`）。

### 假人加入/退出消息
给 Carpet 假人的加入/退出消息加上“假的”和“由 xxx 召唤”信息。

| 规则 | 默认值 | 说明 |
|---|---|---|
| `fakePlayerJoinLeaveMessage` | `true` | 是否启用 |
| `fakePlayerJoinLeaveMessageMode` | `tooltip` | `tooltip`：悬停名字显示；`inline`：直接拼接在消息后 |

- 召唤者来自 `/player <name> spawn` 的命令来源；控制台显示“服务器”，查不到显示“未知”。
- 示例规则：`enableExampleFeature`（`true`）、`exampleFeatureLimit`（`4`，可选 `1/2/4/8`）。

## 命令

- `/carpetaddon` — 查看和修改规则
- `/carpetaddon hello` — 示例命令

## 构建

需要 JDK 25（编译目标 Java 21）。

```sh
./gradlew build
```

产物：`build/libs/carpet-addon-0.1.0.jar`

## 许可证

[GNU GPL v3.0](LICENSE)（GPL-3.0-only）
