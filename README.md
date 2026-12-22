# carpet-DeepForgeT-addition (DFT)

**中文** | [English](README_en.md)

Carpet Mod 附属模组，适用于 Minecraft 1.21.11（Fabric）。模组 id：`carpet-addon`，简称 DFT。
这个mod不止可以用于DFT server你也可以使用如果你有想要的功能可以提issue有问题也可以反馈给我或者你的你有需要的版本也可以告诉我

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

### QuickCraft 轻松放置实体
允许装了 [QuickCraft](https://modrinth.com/mod/quickcraft-yiyihehe) 的客户端按 Litematica 投影右键放置实体（召唤生物、盔甲架、矿车、船、掉落物等）。移植自 [Carpet-FGA-Addition](https://github.com/halfkite/Carpet-FGA-Addition) 的 `quickCraftEasyPlaceEntities`。

| 规则 | 默认值 | 说明 |
|---|---|---|
| `quickCraftEasyPlaceEntities` | `false` | 是否启用 |

- 客户端需要 QuickCraft（投影功能还需要 Litematica 和 MaLiLib）；服务端只需本附属，客户端没装 QuickCraft 也能正常连服
- 协议通道：`quickcraft:entity_place_hello` / `entity_place_request`（客户端 → 服务端）、`entity_place_capability` / `entity_place_result`（服务端 → 客户端），`PROTOCOL_VERSION = 2`
- 客户端只提交候选 NBT，全部权威在服务端：距离（`entityInteractionRange`，上限 64）、维度、区块加载、`mayInteract` 权限、实体类型存在性、NBT 大小上限 256 KB、实体树深度 8 / 数量 16、速度上限 4
- 会话 token 每次 hello 重新生成并绑定玩家 UUID；nonce 一次性，保留最近 64 个；两次请求之间至少间隔 2 刻
- 根实体的 `UUID` / `Pos` / `Motion` / `Rotation` / `Dimension` / `Passengers` / `Leash` / `Owner` / `Attributes` / `ActiveEffects` / `Invulnerable` / `NoAI` / `Command` 等都从客户端 NBT 里剥掉；TNT 矿车与苦力怕的 `Fuse`，熔炉矿车的 `Fuel`，掉落物的 `Age` 与 `PickupDelay` 同样剥掉
- 材料按实体 NBT 从玩家背包重新计算并合并等价物品，容器载具按实际容量校验（漏斗矿车 5、箱子矿车/箱船 27、羊驼 `Strength × 3`、驴/骡 15）；雪傀儡、铁傀儡、铜傀儡、凋灵按建造材料计算；创造模式且请求带 `creativeMaterialBypass` 时不扣材料
- 碰撞 / 世界边界 / 附着合法性 / 加入世界失败都不确认成功；扣料后加入失败会恢复扣料前的背包快照
- 会话在玩家断开连接时清理，服务端关闭时全部清空

### QuickCraft 自动合成
允许客户端请求服务端按原版工作台配方合成缺少的材料（船 / 箱船 / 竹筏 / 矿车等），配合轻松放置实体和投影打印机使用。**这个功能必须由装了本附属并开启规则的服务端提供**：客户端只有在收到 `enabled=true` 的能力包后才会发起请求。

| 规则 | 默认值 | 说明 |
|---|---|---|
| `quickCraftAutoCraft` | `false` | 是否启用自动合成端点 |
| `quickCraftAutoCraftWhitelist` | `[boat, raft, minecart]` | 白名单：元素可为 `*`（全部）、完整物品 ID（`minecraft:oak_boat`）或匹配物品路径整名/`_后缀` 的关键字（不做子串匹配） |

- 协议通道：`carpet-addon:craft_hello` / `craft_request`（客户端 → 服务端）、`craft_capability` / `craft_result` / `craft_missing`（服务端 → 客户端），`PROTOCOL_VERSION = 2`
- 客户端只说"要合成什么物品、做几次"（`count` 为合成次数，单次上限 64），服务端用 `RecipeManager` 重新找配方、校验并扣背包材料
- 只接受原版形状/无序工作台配方（`ShapedRecipe` / `ShapelessRecipe`）；带容器返还物的配方（奶桶等）直接拒绝，避免吞物品
- 材料不够时返回 `NO_MATERIAL`，没有配方返回 `NO_RECIPE`，白名单外返回 `NOT_ALLOWED`；同一 nonce 只能请求一次（服务端只记最近 64 个，超出窗口的旧 nonce 视为新请求），两次请求至少间隔 2 刻
- `NO_MATERIAL` 时会先发 `craft_missing`（nonce + 缺失原料的候选物品 ID 列表），客户端可据此（装了快速潜影盒且开关打开时）从潜影盒把原料取进背包后重试合成
- 会话 token 与轻松放置实体同款：每次 hello 重新生成、绑定玩家 UUID，断线/关服清理

## 命令

- `/carpet` — 查看附属名字/版本与分类（`DFT`）
- `/carpet list dft` — 查看 DFT 分类的规则
- `/carpet fakePlayerJoinLeaveMessage true` / `false`
- `/carpet fakePlayerJoinLeaveMessageMode tooltip` / `inline`
- `/carpet inventorySync true` / `false`
- `/carpet inventorySyncInterval 100`
- `/carpet inventorySyncAsync true` / `false`
- `/carpet quickCraftEasyPlaceEntities true` / `false`
- `/carpet quickCraftAutoCraft true` / `false`
- `/carpet quickCraftAutoCraftWhitelist [boat, raft, minecart]` / `*`

## 构建

需要 JDK 25（编译目标 Java 21）。

```sh
./gradlew build
```

产物：`build/libs/DFT-0.6.0-beta.1.jar`（modid 仍是 `carpet-addon`）

版本规则：未经联机实测的构建使用 `-beta.N` 预发布版本号，GitHub Release 标记为 prerelease；只有实测通过的版本才用正式版本号。

## 许可证

[MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)（SPDX：`LicenseRef-MITNC-1.0`）

MIT 式宽松许可，但明确排除 Anthropic, PBC 及其关联方（不授予其任何权利，并保留文本与数据挖掘的排除声明）。详见 [the-shop/mitnc](https://github.com/the-shop/mitnc)。

轻松放置实体协议与实现移植自 [Carpet-FGA-Addition](https://github.com/halfkite/Carpet-FGA-Addition)（MIT License, Copyright (c) 2026 halfkite）
与 [QuickCraft](https://github.com/qk-yiyihehe/quickcraft)（MIT License）。
