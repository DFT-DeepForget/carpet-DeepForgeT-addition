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

规则已并入 Carpet 主设置管理器：`/carpet` 下能看到附属名字与版本，规则归入独立分类 **DFT**（`/carpet list dft`）。

### 假人加入/退出消息
给 Carpet 假人的加入/退出消息加上“假的”和“由 xxx 召唤”信息。

| 规则 | 默认值 | 说明 |
|---|---|---|
| `fakePlayerJoinLeaveMessage` | `true` | 是否启用 |
| `fakePlayerJoinLeaveMessageMode` | `tooltip` | `tooltip`：悬停名字显示；`inline`：直接拼接在消息后 |

- 召唤者来自执行命令的来源（玩家 / 控制台 / 命令方块）；控制台显示“服务器”，查不到显示“未知”。
- 召唤者记录保存在世界目录的 `carpetaddon-summoners.json`，服务器重启后仍能识别。

### 物品栏同步
玩家操作容器后立即用原版同步包重发当前界面完整内容，并定期兜底同步物品栏，修复服务端与客户端物品栏数据不一致。

| 规则 | 默认值 | 说明 |
|---|---|---|
| `inventorySync` | `true` | 是否启用 |
| `inventorySyncInterval` | `100` | 同步间隔（游戏刻），可选 `20` / `40` / `100` / `200` |
| `inventorySyncAsync` | `true` | 定期兜底同步的发包放到后台线程（快照仍在主线程） |

- 仅服务端生效，原版客户端可用（客户端不需要安装本模组）
- 玩家点击/关闭容器、合成、创造模式取物等操作后立即同步（同一刻合并为一次），不用等周期
- 默认每 5 秒兜底同步一次物品栏（及打开中的容器），其余刻只做一次判断，开销很小
- `inventorySyncAsync`（默认开）：定期兜底同步的发送交给单独后台线程；快照仍在主线程生成，即时同步仍在主线程处理（避免与原版更新包乱序）
- Carpet 假人没有客户端，会被跳过，不发送无用数据包

## 命令

- `/carpet` — 查看附属名字/版本与分类（`DFT`）
- `/carpet list dft` — 查看 DFT 分类的规则
- `/carpet fakePlayerJoinLeaveMessage true` / `false`
- `/carpet fakePlayerJoinLeaveMessageMode tooltip` / `inline`
- `/carpet inventorySync true` / `false`
- `/carpet inventorySyncInterval 100`
- `/carpet inventorySyncAsync true` / `false`

## 构建

需要 JDK 25（编译目标 Java 21）。

```sh
./gradlew build
```

产物：`build/libs/carpet-addon-0.4.1.jar`

## 许可证

[GNU GPL v3.0](LICENSE)（GPL-3.0-only）
