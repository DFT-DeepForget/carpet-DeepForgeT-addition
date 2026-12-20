# Carpet Addon（Fabric 1.21.11）实施方案（A 阶段产出）

> 编写：子代理 A（PLAN） · 核实日期：2026-12-20 · 工作区根：`D:\ds\DeepForgeT'scarpet`
> Gradle 项目根（B 阶段由 `mc_scaffold` 创建，A 阶段不得预建）：`D:\ds\DeepForgeT'scarpet\carpet-addon`
> 约定：标注 `[已核实]` 的条目有 1.21.11 分支源码 / maven 元数据出处（见文末“来源与核实记录”）；标注 `[UNVERIFIED]` 的条目需在 B/C/D 阶段用编译器或 javap 确认。

---

## 1. 五 行摘要

1. **平台/版本**：Fabric + Minecraft 1.21.11（现代线，JDK 25 toolchain、字节码 release 21、`fabric.mod.json` 要求 java >=21）；Carpet 依赖 `carpet:fabric-carpet:1.21.11-1.4.194+v260107`（masa.dy.fi maven）。
2. **文件布局**：`carpet-addon/` Gradle 项目（mc_scaffold 生成）+ 5 个 Java 类（主类、CarpetExtension、Settings、命令、Mixin）+ `fabric.mod.json` + `carpet-addon.mixins.json` + `assets/carpet-addon/lang/{en_us,zh_cn}.json`，外加本 `PLAN.md`（位于工作区根，不在 Gradle 项目内）。
3. **B（骨架）**：`mc_scaffold(fabric, 1.21.11, javaVersion=25)` → build.gradle 加 masa 仓库与 carpet 依赖、编译 release 设为 21 → 改写 `fabric.mod.json` → 生成 `carpet-addon.mixins.json`（先空 mixins）→ 跑一次 `mc_gradle build` 冒烟。
4. **C（内容）**：`CarpetAddonMod`、`CarpetAddonExtension`、`CarpetAddonSettings`（boolean + int 两条示例规则）、`/carpetaddon hello` 命令（挂到已存在的 `carpetaddon` 根节点）、无害 `ItemStackMixin`、`en_us/zh_cn` 翻译（含 `FEATURE` 与自定义类别）。
5. **头号风险**：Mixin 注入点 `ItemStack#getCount()` 编译期无法验证，D 必须用 javap 核对 loom 映射后的 MC jar 或 refmap；其次是路径含撇号（`DeepForgeT'scarpet`）与首次构建下载耗时长。

---

## 2. 版本矩阵与依赖坐标

### 2.1 版本矩阵

| 组件 | 取值 | 依据 / 状态 |
|---|---|---|
| Minecraft | `1.21.11` | 用户已确认 |
| 平台 | Fabric（仅 Fabric） | 用户已确认 |
| 时代判定 | 现代线（1.20.5–1.21.x 区间，JDK 21 级；本项目用 JDK 25 编译、release 21） | 分支源码 `gradle.properties`：`minecraft_version=1.21.11`；Carpet `fabric.mod.json`：`"java": ">=21"` `[已核实]` |
| Java toolchain | 25（本机 `C:\Program Files\Java\jdk-25.0.4.1`，`JAVA_HOME` 未设置） | 用户环境；由 Gradle toolchain 自动定位（`mc_scaffold(javaVersion=25)` 负责写入） |
| Java 字节码 release | 21（`options.release = 21`） | 计划要求；同时兼容 Java 21/25 运行时且不必下载 JDK 21。**若 scaffold 生成的就是 21 则不改，若生成 25 则改为 21**（见 §4.2） |
| Fabric Loader | 以 scaffold 实际为准（预期 `0.19.3`） `[UNVERIFIED]` | Carpet 1.21.11 分支 `gradle.properties`：`loader_version=0.18.2`，其 `fabric.mod.json` 要求 `fabricloader >=0.18.2` `[已核实]` |
| Fabric API | 以 scaffold 实际为准（预期 `0.141.6+1.21.11`） `[UNVERIFIED]` | Carpet 自身用 `fabric_version=0.134.0+1.21.9` 构建（同分支 gradle.properties）`[已核实]` |
| Fabric Loom | 以 scaffold 实际为准（预期 `remap 1.17.19`） `[UNVERIFIED]` | scaffold 模板为唯一事实来源 |
| Gradle Wrapper | 以 scaffold 实际为准（预期 `9.5.1`） `[UNVERIFIED]` | scaffold 模板 |
| Carpet | `carpet:fabric-carpet:1.21.11-1.4.194+v260107` | masa maven `maven-metadata.xml` 中存在该版本；1.21.11 分支 `gradle.properties` 中 `mod_version = 1.4.194` `[已核实]` |
| Mixin 兼容级别 | `JAVA_21` | 与 release 21 对齐；sponge-mixin 版本由 loom/loader 带入（不在 build.gradle 显式写） |
| modid / 包 / 显示名 | `carpet-addon` / `com.example.carpetaddon` / `Carpet Addon` | 用户已确认 |
| SettingsManager identifier / fancyName | `carpetaddon` / `Carpet Addon` | 用户已确认 |

### 2.2 Maven 仓库与依赖坐标

```groovy
repositories {
    // 其余仓库（mavenCentral、maven.fabricmc.net 等）保留 mc_scaffold 生成的内容
    maven { url = uri("https://masa.dy.fi/maven") }   // Carpet 官方 maven
}

dependencies {
    // 其余（fabric-loader、fabric-api 等）保留 mc_scaffold 生成的内容
    modImplementation "carpet:fabric-carpet:1.21.11-1.4.194+v260107"
}
```

- 仓库 URL 写法用 `url = uri("...")`，避免 Gradle 9 下 `url = "字符串"` 的兼容性差异。
- 依赖范围用 `modImplementation`：本项目把 Carpet 当作**必需前置**（`fabric.mod.json` 的 `depends.carpet`），不是软依赖，因此不用 `compileOnly`。这也满足“编译通过即可”的验证目标，dev 运行时（虽然不启动）也可见 Carpet。
- Carpet 的传递依赖（fabric-api 等）会由 loom 解析；若与 scaffold 的 fabric-api 版本冲突，Gradle 默认取高版本，不需要额外 exclude。
- `masa.dy.fi` 不在 `mc_network` 的镜像代理范围内：`mirrors=true` 只代理 Maven Central 和 Gradle 插件门户，masa.dy.fi 与 Fabric maven 仍直连。

### 2.3 `fabric.mod.json` 的依赖约束

```json
"depends": {
  "fabricloader": ">=0.19.3",
  "minecraft": "~1.21.11",
  "java": ">=21",
  "carpet": ">=1.4.194",
  "fabric-api": "*"
}
```

- `fabricloader` 下界用 scaffold 实际生成的 loader 版本（上面 `>=0.19.3` 为预期值）；也可以直接用 `>=0.18.2`（Carpet 自身要求的下界）。
- `carpet >=1.4.194` 对 Carpet 版本串 `1.21.11-1.4.194+v260107` 的判定：Fabric 语义化版本核心为 `1.21.11`（> `1.4.194`），满足 `>=1.4.194`；若加载器报不满足（极不可能），退路是 `"carpet": "*"`。
- `"minecraft": "~1.21.11"` 按用户确认保留；注意 Carpet 本体是精确 `"minecraft": "1.21.11"`。`~1.21.11` 会放行 1.21.12+，对依赖 Mixin 注入点的 mod 偏宽松，如需收紧可改精确 `"1.21.11"`（属用户确认项，默认不改）。

---

## 3. 文件结构树与所有权

所有权：**B** = 骨架（infra + 可编译的最小工程）；**C** = 内容（功能代码/资源）；**D** = 审查与验证（不改源码，只报告；构建失败时由宿主路由回 B/C 修复）。

```
D:\ds\DeepForgeT'scarpet\
├── PLAN.md                                   [A 已完成] 本文件
└── carpet-addon\                             [B: mc_scaffold 创建；A 阶段不得存在/预建任何文件]
    ├── gradlew                               [B] scaffold 生成（Unix 启动脚本）
    ├── gradlew.bat                           [B] scaffold 生成（Windows 启动脚本）
    ├── gradle\wrapper\gradle-wrapper.jar     [B] scaffold 生成
    ├── gradle\wrapper\gradle-wrapper.properties [B] scaffold 生成（固定 Gradle 版本，不改）
    ├── settings.gradle                       [B] scaffold 生成；如需确认 pluginManagement 仓库保持原样
    ├── build.gradle                          [B] scaffold 生成后修改：masa 仓库 + carpet 依赖 + release 21（若需）
    ├── gradle.properties                     [B] scaffold 生成（mod 版本、group、JVM 参数等）
    ├── .gitignore                            [B] scaffold 生成，不改
    ├── README.md                             [B 生成占位，C 补充构建/使用说明]
    ├── src\main\java\com\example\carpetaddon\
    │   ├── CarpetAddonMod.java               [C] ModInitializer 主类（B 阶段保留 scaffold 占位，C 重写）
    │   ├── CarpetAddonExtension.java         [C] implements carpet.CarpetExtension（含 SettingsManager 单例、翻译加载）
    │   ├── CarpetAddonSettings.java          [C] 两条 @Rule 示例规则
    │   ├── command\CarpetAddonCommand.java   [C] /carpetaddon hello（Brigadier）
    │   └── mixin\ItemStackMixin.java         [C] 无害空操作 Mixin
    └── src\main\resources\
        ├── fabric.mod.json                   [B] scaffold 生成后修改（id/name/entrypoints/mixins/depends）
        ├── carpet-addon.mixins.json          [B 创建（mixins 先为空数组）；C 填入 ItemStackMixin]
        └── assets\carpet-addon\lang\
            ├── en_us.json                    [C] 英文翻译
            └── zh_cn.json                    [C] 中文翻译
```

说明：
- 运行/构建产物（`build/`、`.gradle/`、`run/`）不列入所有权，D 构建时自动生成。
- `carpet-addon` 目录在 A 阶段不存在；B 调 `mc_scaffold` 前不要手工在该目录写任何东西（工具的 `targetDir` 必须不存在或为空）。
- 若 scaffold 生成 `src/client`、`src/main/java/.../client/` 等额外结构，保留不动，不影响本方案。

---

## 4. 各文件实现要点

> 以下代码为草图，用于锁定 API 与关键写法；import 以 1.21.11 mojmap 名为准（编译期会校验全部 import/签名，除 Mixin 目标字符串外）。

### 4.1 `src/main/resources/fabric.mod.json`（B 修改）

```json
{
  "schemaVersion": 1,
  "id": "carpet-addon",
  "version": "${version}",
  "name": "Carpet Addon",
  "description": "A Carpet Mod addon template for Minecraft 1.21.11.",
  "authors": ["Carpet Addon"],
  "license": "MIT",
  "environment": "*",
  "entrypoints": {
    "main": ["com.example.carpetaddon.CarpetAddonMod"]
  },
  "mixins": ["carpet-addon.mixins.json"],
  "depends": {
    "fabricloader": ">=0.19.3",
    "minecraft": "~1.21.11",
    "java": ">=21",
    "carpet": ">=1.4.194",
    "fabric-api": "*"
  }
}
```

- 保留 scaffold 自动生成的 `"version": "${version}"`、`"accessWidener"`（若有，保留）、`"icon"`（若有则保留）、`"contact"` 等字段，只改/补上面列出的键。
- `entrypoints.main` 是 **main**（`ModInitializer`），不是 `server`/`client`。`[已核实]` Carpet 自身把 `CarpetServer.onGameStarted` 挂在 `server`/`client` 入口，其源码注释明确说明这是为了让扩展能在 `ModInitializer`（main）里先注册；Fabric Loader 先执行 main 入口，再执行 server/client 入口，因此时序成立。
- `mixins` 指向 `carpet-addon.mixins.json`（文件名与 modid 对应）。

### 4.2 `build.gradle`（B 修改）

需要改动的点（其余保持 scaffold 生成内容）：

1. `repositories { ... }` 增加 `maven { url = uri("https://masa.dy.fi/maven") }`。
2. `dependencies { ... }` 增加 `modImplementation "carpet:fabric-carpet:1.21.11-1.4.194+v260107"`。
3. Java 编译目标：检查 scaffold 生成的两处，满足其一即可——
   - `java { toolchain { languageVersion = JavaLanguageVersion.of(25) } }` 保留（本机 JDK 25）。
   - 编译任务上 `options.release = 21`；scaffold 若写成 `options.release = 25` 或 `sourceCompatibility/targetCompatibility = 25`，改为 21 / `JavaVersion.VERSION_21`。
   - 判断标准：`build/classes/java/main/*.class` 的 major version 为 65（Java 21）。D 可在构建后用 javap 验证：`javap -verbose ... | findstr major`。
4. 不要手写 wrapper、不要改 `gradle-wrapper.properties`、不要加 `org.gradle.configuration-cache=true`（Loom 与配置缓存兼容性未验证；Carpet 自身也显式关闭）。
5. 若 scaffold 生成的 `build.gradle` 有 `loom { ... }` 配置（如 `splitEnvironmentSourceSets()`、mixin 默认 refmap 配置），保持原样；`mixin` 类放在 `src/main/java` 下，`carpet-addon.mixins.json` 的 `package` 与类所在包一致即可。

### 4.3 `src/main/resources/carpet-addon.mixins.json`（B 创建，C 补充）

B 阶段（先保证可编译、B 自己的冒烟构建可过）：

```json
{
  "required": true,
  "package": "com.example.carpetaddon.mixin",
  "compatibilityLevel": "JAVA_21",
  "mixins": [],
  "injectors": {
    "defaultRequire": 1
  }
}
```

C 阶段把 `"mixins": []` 改为 `"mixins": ["ItemStackMixin"]`。

- `compatibilityLevel` 用 `JAVA_21`（与字节码 release 21 一致）；即使编译 JDK 是 25，也不要写 `JAVA_25`。
- 若 scaffold 自带的 mixin json 已有 `"minVersion"`、`"client"`、`"server"` 等字段，保留。
- `"required": true`：注入失败会在启动时报错（本项目不启动，但保持模板默认设置即可）。

### 4.4 `CarpetAddonMod.java`（C 重写）

```java
package com.example.carpetaddon;

import carpet.CarpetServer;
import net.fabricmc.api.ModInitializer;

public class CarpetAddonMod implements ModInitializer {
    public static final String MOD_ID = "carpet-addon";

    @Override
    public void onInitialize() {
        // Carpet 官方要求：扩展必须在 ModInitializer（main 入口）里注册，不要用 mixin 注入 Carpet 注册
        CarpetServer.manageExtension(new CarpetAddonExtension());
    }
}
```

来源：`carpet.CarpetServer#manageExtension(CarpetExtension)` 为 public static，其 javadoc 明确“Should be called before Carpet's startup, like in Fabric Loader's ModInitializer” `[已核实]`；`manageExtension` 内部检测到通过 mixin 注册会打印告警 `[已核实]`。

### 4.5 `CarpetAddonExtension.java`（C）

```java
package com.example.carpetaddon;

import carpet.CarpetExtension;
import carpet.api.settings.SettingsManager;
import com.example.carpetaddon.command.CarpetAddonCommand;
import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

public class CarpetAddonExtension implements CarpetExtension {
    public static final String MANAGER_ID = "carpetaddon";   // 命令名 / 翻译 key 前缀 / 配置文件名
    public static final String FANCY_NAME = "Carpet Addon";

    private static final SettingsManager MANAGER = new SettingsManager(modVersion(), MANAGER_ID, FANCY_NAME);

    private static String modVersion() {
        return FabricLoader.getInstance().getModContainer(CarpetAddonMod.MOD_ID)
                .map(m -> m.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    @Override
    public void onGameStarted() {
        // 由 Carpet 在游戏启动、世界加载前调用（Carpet 的 server/client 入口晚于我们的 main 入口）
        MANAGER.parseSettingsClass(CarpetAddonSettings.class);
    }

    @Override
    public SettingsManager extensionSettingsManager() {
        return MANAGER;   // Carpet 负责 attachServer、注册 /carpetaddon 命令、读写 carpetaddon.conf
    }

    @Override
    public String version() {
        return modVersion();
    }

    @Override
    public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext commandBuildContext) {
        CarpetAddonCommand.register(dispatcher);
    }

    @Override
    public Map<String, String> canHasTranslations(String lang) {
        String path = "assets/" + CarpetAddonMod.MOD_ID + "/lang/" + lang + ".json";
        try (InputStream in = CarpetAddonExtension.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                return Collections.emptyMap();
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                Map<String, String> translations = new Gson().fromJson(reader, Map.class);
                return translations != null ? translations : Collections.emptyMap();
            }
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }
}
```

要点与已核实事实：
- `CarpetExtension` 位于包 `carpet`（**不是** `carpet.api`），文件 `src/main/java/carpet/CarpetExtension.java`；默认方法含 `onGameStarted()`、`registerCommands(CommandDispatcher<CommandSourceStack>, CommandBuildContext)`、`extensionSettingsManager()`、`version()`、`canHasTranslations(String)` 等 `[已核实]`。
- `SettingsManager` 在 `carpet.api.settings`，构造签名 `SettingsManager(String version, String identifier, String fancyName)`，identifier 即命令名 `[已核实]`。
- `onGameStarted()` 中调 `parseSettingsClass(...)` 是 Carpet 自己的做法（`CarpetServer.onGameStarted` 同样先 parse 再回调扩展）`[已核实]`。
- Carpet 调用顺序（`CarpetServer.registerCarpetCommands`）：先 `forEachManager(sm -> sm.registerCommand(...))` 注册 `/carpetaddon`，**再**遍历扩展调 `registerCommands(dispatcher, ctx)` `[已核实]`。因此 4.7 中命令可以安全地取到已存在的 `carpetaddon` 根节点。
- `version()` 与 `SettingsManager` 的 version 参数一致（取 `fabric.mod.json` 的版本号），`/carpetaddon` 输出会显示它。
- `canHasTranslations(lang)`：Carpet 把扩展返回的 Map 直接并入其翻译表；路径必须是 `assets/<modid>/lang/<lang>.json`（modid 是 `carpet-addon`，不是 manager id）；Gson `fromJson` 默认宽松解析（允许注释），但本方案的文件仍是标准 JSON `[已核实 key 机制；Gson 宽松行为为通用知识]`。
- 旧 API 禁用清单：`carpet.settings.SettingsManager`、`carpet.settings.Rule`（含 `desc`/`category`/`extra` 成员）、`customSettingsManager()`、`getRule()`，一律不出现。

### 4.6 `CarpetAddonSettings.java`（C）

```java
package com.example.carpetaddon;

import carpet.api.settings.Rule;
import carpet.api.settings.RuleCategory;

public class CarpetAddonSettings {
    /** 自定义类别（翻译 key: carpetaddon.category.example） */
    public static final String CATEGORY_EXAMPLE = "example";

    /** 示例 boolean 规则：选项 true/false 由 Carpet 自动推断 */
    @Rule(categories = {CATEGORY_EXAMPLE, RuleCategory.FEATURE})
    public static boolean enableExampleFeature = true;

    /** 示例 int 规则：strict 规则必须给 options（翻译 key 见 4.9） */
    @Rule(categories = {CATEGORY_EXAMPLE}, options = {"1", "2", "4", "8"}, strict = true)
    public static int exampleFeatureLimit = 4;
}
```

- `@Rule` 成员（1.21.11）：`categories()`（必填，String[]）、`options()`（默认 `{}`）、`strict()`（默认 `true`）、`appSource()`、`validators()`、`conditions()`；**没有** `desc`/`category`/`extra` 成员 `[已核实]`。
- 可注解字段类型：boolean/int/double/String/long/float/枚举；boolean 与枚举自动推断选项（`Rule.java` javadoc）`[已核实]`。
- `CATEGORY_EXAMPLE`、`RuleCategory.FEATURE` 都是编译期常量，可作为注解参数。`RuleCategory.FEATURE = "feature"` 等常量均存在 `[已核实]`。
- 规则名 = 字段名（`enableExampleFeature`、`exampleFeatureLimit`），会出现在命令、conf 文件与翻译 key 中；不要起名 `hello`/`list`/`setDefault`/`removeDefault`，避免与 `/carpetaddon hello` 及 Carpet 内建子命令冲突。
- 类别只用了 `example`（自定义）和 `feature`（内置），所以 4.9 的翻译只需 `carpetaddon.category.example` 与 `carpetaddon.category.feature` 两条类别 key。若 C 之后增加类别/规则，必须同步补 key。

### 4.7 `command/CarpetAddonCommand.java`（C）

```java
package com.example.carpetaddon.command;

import com.example.carpetaddon.CarpetAddonExtension;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class CarpetAddonCommand {
    private CarpetAddonCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> hello = Commands.literal("hello")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal("Hello from Carpet Addon!"), false);
                    return 1;
                });

        // Carpet 会先注册 /carpetaddon（SettingsManager#registerCommand），这里把 hello 挂到同一字面量节点下
        CommandNode<CommandSourceStack> existing = dispatcher.getRoot().getChild(CarpetAddonExtension.MANAGER_ID);
        if (existing instanceof LiteralCommandNode<CommandSourceStack> literal) {
            literal.addChild(hello.build());
        } else {
            // 兜底：Brigadier 的 register 对同名根字面量做合并（addChild/merge），不会抛异常也不会覆盖原有 executes
            dispatcher.register(Commands.literal(CarpetAddonExtension.MANAGER_ID).then(hello));
        }
    }
}
```

要点：
- **不能**自己用 `dispatcher.register(literal("carpetaddon").executes(...))` 重建根命令（会覆盖 Carpet 的 manager 命令），推荐 `addChild` 到已存在的节点；`CommandNode#addChild` 为 public `[已核实：Brigadier 源码]`。
- Brigadier 在 `RootCommandNode.addChild` 中对同名节点走 `merge`（仅在 newNode 有 executes 时替换命令，子节点合并）；Fabric Wiki 也说明同名 literal 重复注册会“只新增分支”。但为稳妥仍优先 `getChild` + `addChild`，兜底分支仅用于 manager 命令未注册的异常情况 `[已核实：Brigadier register → root.addChild；Fabric Wiki]`。
- 子命令名 `hello` 与 `argument("rule", StringArgumentType.word())` 同级：Brigadier 在解析时**字面量优先于参数匹配**，故 `/carpetaddon hello` 命中的是字面量命令；只要没有名为 `hello` 的规则，就不存在歧义。
- `ctx.getSource().sendSuccess(Supplier<Component>, boolean)`：1.20+ mojmap 的常见签名，1.21.11 预期不变，但未从源码逐字核对 → `[UNVERIFIED]`；**编译期会直接暴露**。失败时的等效替换：`ctx.getSource().sendSystemMessage(Component.literal("..."))`（或 Carpet 内部 `Messenger.m`，不推荐依赖非 API）。`Commands.literal`、`Component.literal` 均为 1.21.11 mojmap 标准名。
- 不注册任何权限要求（与示例性质一致）；不要改动 manager 的 `list`/`setDefault`/`removeDefault` 子命令。

### 4.8 `mixin/ItemStackMixin.java`（C）

```java
package com.example.carpetaddon.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    /** 无害占位注入：位于 getCount() 头部，不读取/不修改任何状态，也不取消调用 */
    @Inject(method = "getCount", at = @At("HEAD"))
    private void carpetaddon$onGetCount(CallbackInfoReturnable<Integer> cir) {
        // no-op
    }
}
```

- 目标 `net.minecraft.world.item.ItemStack#getCount()I`：高稳定性目标，但**必须静态核对**（见 §5.3）。`@Inject` 的 `method` 是字符串，删错/改名后编译仍可能通过（Mixin 注解处理器只在 refmap 里记录不到目标或打 warning），所以这是本项目唯一“编译通过 ≠ 注入点正确”的点。
- 返回 `int` 的方法的注入处理器需使用 `CallbackInfoReturnable<Integer>`；`HEAD` 注入不 `cancel`/不 `setReturnValue` 即为空操作。
- 若 `getCount` 在 1.21.11 中不存在（预期不会），备选目标按优先级：`ItemStack#isEmpty()Z`、`ItemStack#getItem()Lnet/minecraft/world/item/Item;`、`net.minecraft.world.level.Level#getGameTime()J`；换目标时同步改 `method` 字符串并按 §5.3 重新核对。
- 清单文件 `carpet-addon.mixins.json` 中 `mixins` 加 `"ItemStackMixin"`。

### 4.9 翻译文件（C）

两文件位于 `src/main/resources/assets/carpet-addon/lang/`（命名空间 = modid），JSON 的 key 前缀 = manager identifier `carpetaddon`。key 格式 `[已核实]`（`TranslationKeys.java` + `RuleHelper.java`）：
- 规则描述：`<managerId>.rule.<rule>.desc`
- 规则别名：`<managerId>.rule.<rule>.name`
- 额外说明：`<managerId>.rule.<rule>.extra.<index>`（从 0 连续，缺 key 时 Carpet 跳过该行）
- 类别：`<managerId>.category.<category>`（自建 manager 用 manager id 而不是 `carpet`；`RuleHelper.translatedCategory` 用 `TranslationKeys.CATEGORY_PATTERN = "%s.category.%s"` 格式化，Carpet 内置的 `carpet.category.feature` 不会自动用于 `carpetaddon`）

`en_us.json`：

```json
{
  "carpetaddon.category.example": "Carpet Addon",
  "carpetaddon.category.feature": "Feature",
  "carpetaddon.rule.enableExampleFeature.name": "Enable Example Feature",
  "carpetaddon.rule.enableExampleFeature.desc": "A harmless example boolean rule for Carpet Addon.",
  "carpetaddon.rule.enableExampleFeature.extra.0": "This rule only demonstrates the addon settings template.",
  "carpetaddon.rule.exampleFeatureLimit.name": "Example Feature Limit",
  "carpetaddon.rule.exampleFeatureLimit.desc": "A harmless example integer rule with allowed options.",
  "carpetaddon.rule.exampleFeatureLimit.extra.0": "Allowed values: 1, 2, 4, 8."
}
```

`zh_cn.json`：

```json
{
  "carpetaddon.category.example": "Carpet Addon",
  "carpetaddon.category.feature": "功能",
  "carpetaddon.rule.enableExampleFeature.name": "启用示例功能",
  "carpetaddon.rule.enableExampleFeature.desc": "Carpet Addon 的无害示例布尔规则。",
  "carpetaddon.rule.enableExampleFeature.extra.0": "此规则仅用于演示附属的设置模板。",
  "carpetaddon.rule.exampleFeatureLimit.name": "示例功能上限",
  "carpetaddon.rule.exampleFeatureLimit.desc": "带可选值的无害示例整数规则。",
  "carpetaddon.rule.exampleFeatureLimit.extra.0": "可用值：1、2、4、8。"
}
```

- 两个文件 key 集合保持一致；JSON 必须为合法 UTF-8（无 BOM），中文直接写汉字（不要 `\uXXXX` 也可）。
- `carpetaddon.category.feature` 是用户特别要求的“FEATURE 这类内置类别也要为 carpetaddon 补齐”。
- 若 C 新增规则/类别，必须同步两份文件。Carpet 的 `/carpetaddon` 命令自身文案（`carpet.settings.command.*`）由 Carpet 本体翻译，不需要本项目提供。

---

## 5. 构建与验证步骤

### 5.1 B 阶段（骨架冒烟）

1. 确认 `D:\ds\DeepForgeT'scarpet\carpet-addon` 不存在或为空（A 阶段未创建）。
2. 调用 `mc_scaffold(platform="fabric", targetDir="D:\\ds\\DeepForgeT'scarpet\\carpet-addon", name="carpet-addon", packageName="com.example.carpetaddon", minecraftVersion="1.21.11", javaVersion=25)`。
3. 读取生成的 `build.gradle`、`gradle.properties`、`gradle/wrapper/gradle-wrapper.properties`、`fabric.mod.json`、`settings.gradle`，记录实际 loom / Gradle / loader / fabric-api 版本，核对 §2.1 的“预期值”。
4. 按 §4.2 修改 `build.gradle`；按 §4.1 修改 `fabric.mod.json`；按 §4.3 创建 `carpet-addon.mixins.json`。
5. 冒烟构建：`mc_gradle(projectDir="D:\\ds\\DeepForgeT'scarpet\\carpet-addon", task="build", timeoutMs=900000)`；注释掉任何尚未存在的引用（B 阶段不应引用 `CarpetAddonExtension` 等 C 文件；`fabric.mod.json` 的 `entrypoints.main` 指向 scaffold 生成的 `com.example.carpetaddon.CarpetAddonMod`，B 阶段该类仍是 scaffold 占位）。
6. 若首次构建因网络失败（`UnknownHostException` / `Could not resolve` / 连接重置）：先 `mc_network(action="diagnose")`，再用 `mc_gradle(..., mirrors=true)` 重试；masa.dy.fi / maven.fabricmc.net 失败需单独诊断，镜像脚本不代理它们。

### 5.2 D 阶段（最终验证）

1. `mc_gradle(projectDir="D:\\ds\\DeepForgeT'scarpet\\carpet-addon", task="build", timeoutMs=900000)`。
   - 首次构建要下载 Gradle 发行版 + loom + MC 1.21.11 + mojmap + fabric-api + carpet，10–15 分钟属正常；超时建议 900000 ms，二次构建 300000 ms 足够。
   - 必须从 `carpet-addon` 目录跑（`projectDir` 指向含 `gradlew` 的项目根），不要从工作区根跑。
2. 验收：退出码 0；存在 `carpet-addon/build/libs/carpet-addon-<version>.jar`；jar 内含 `fabric.mod.json`、`carpet-addon.mixins.json`、`assets/carpet-addon/lang/en_us.json`、`zh_cn.json`、`com/example/carpetaddon/**` 类文件。
3. 字节码版本：`javap -verbose` 任意编译产物（如 `build/classes/java/main/com/example/carpetaddon/CarpetAddonMod.class`），`major version: 65`（Java 21）。
4. **Mixin 注入点静态核对（必须做，编译通过不代表注入点存在）**：
   - 找到 loom 映射后的 named MC jar：先 glob `%USERPROFILE%\.gradle\caches\fabric-loom\**\minecraft-*named*.jar`，找不到再查 `carpet-addon\.gradle\loom-cache\**\*.jar`（loom 1.x 默认在用户目录的 `fabric-loom` 缓存；具体路径以构建日志/实际文件为准）。
   - 用 JDK 25 的 javap 查目标方法：
     ```
     & "C:\Program Files\Java\jdk-25.0.4.1\bin\javap.exe" -p -classpath "<named-mc-jar>" net.minecraft.world.item.ItemStack | Select-String "getCount"
     ```
     预期出现 `public int getCount();`。
   - 同时核对命令里用到的 Mojang 签名（可选）：
     ```
     & "C:\Program Files\Java\jdk-25.0.4.1\bin\javap.exe" -p -classpath "<named-mc-jar>" net.minecraft.commands.CommandSourceStack | Select-String "sendSuccess|sendSystemMessage"
     ```
   - 辅助证据：查看 loom 生成的 refmap（通常在 `carpet-addon/build/classes/java/main/carpet-addon-refmap.json` 或 `build/tmp/compileJava` 下）。若其中有 `"getCount"` 到 intermediary 方法名（`method_xxxx`）的映射，说明 Mixin 注解处理器成功解析了目标；若构建日志出现 `Cannot find target` / refmap 中无 `getCount` 条目，则注入点无效，需要按 §4.8 的备选目标修改并重新构建核对。
   - 补充：`javap -c` 确认该方法体非空且是普通实例方法即可；无需启动游戏。
5. `fabric.mod.json` 复查：id/name/entrypoints/mixins/depends 与 §4.1 一致（注意 `"version": "${version}"` 保留给 loom 展开）；`settings.gradle`/wrapper 未被手改。
6. 不启动服务器/客户端，不跑 `runClient`/`runServer`。

### 5.3 验证边界说明

- 编译期只能验证 Java 类型、import、注解成员、`sendSuccess` 等调用签名，以及注解处理器对 Mixin 目标的**告警/refmap**；它**不能**保证 `method = "getCount"` 的字符串在 1.21.11 运行时确实存在。因此 §5.2 第 4 步是硬性要求。
- 不验证运行时行为（`/carpetaddon hello` 输出、翻译显示、配置读写、Mixin 实际注入），这些超出“只要求编译通过”的范围；如宿主之后要求，可在装有 Carpet 1.21.11 的测试服验证。

---

## 6. 风险、假设与改名清单

### 6.1 风险列表

| # | 风险 | 影响 | 缓解 / 归属 |
|---|---|---|---|
| R1 | **Mixin 注入点无法编译期验证**：`ItemStack#getCount()` 是字符串目标，1.21.11 若改名/移动不会导致编译失败 | 运行时 Mixin 应用失败（本项目的核心功能示例失效） | D 按 §5.2-4 用 javap 查 named MC jar + refmap 双确认；失败则换 §4.8 备选目标重验。归属 D/C |
| R2 | **工作区路径含撇号** `DeepForgeT'scarpet` | Gradle wrapper / loom / Mixin AP / 工具脚本对含 `'` 路径处理不一致时可能报错 | B 首次 `mc_gradle build` 即暴露；若失败，不要写脚本绕过，报告宿主决定是否迁移项目目录。A 已确认 workspace 根目录本身可读写 |
| R3 | **首次构建下载耗时长 / 网络不稳**（Gradle 9.5.1、loom、MC 1.21.11、mojmap、fabric-api、carpet） | 构建超时或 `Could not resolve` | `timeoutMs=900000`；失败先 `mc_network(action="diagnose")` 再 `mirrors=true` 重试；masa.dy.fi 直连失败需报告宿主 |
| R4 | **scaffold 实际版本/模板与预期不一致**（loom 1.17.19 / Gradle 9.5.1 / loader 0.19.3 / fabric-api 0.141.6+1.21.11 / `options.release` 可能已是 25） | 版本号错误或字节码不是 21 | 以 scaffold 实际输出为准；B 读取生成文件后按 §4.2 调整；D 用 javap 验证 major version 65 |
| R5 | `CommandSourceStack.sendSuccess(Supplier<Component>, boolean)` 签名 `[UNVERIFIED]` | 编译失败 | 编译期立即暴露；改用 `sendSystemMessage(Component)`（或查 javap 确认实际签名）后重编 |
| R6 | `fabric.mod.json` 的 `"carpet": ">=1.4.194"` 对 Carpet 版本串 `1.21.11-1.4.194+v260107` 的匹配 | 依赖解析拒载（概率极低，按 semver 1.21.11 > 1.4.194） | 改用 `"carpet": "*"`；不涉及构建编译 |
| R7 | `"minecraft": "~1.21.11"` 偏宽松（Carpet 本体是精确 `1.21.11`） | 未来 1.21.12 可能加载后 Mixin 失败 | 用户已确认该项；在 README 注明，改名时一并考虑改精确 |
| R8 | **JDK 25 运行 Mixin 注解处理器**的兼容性未验证（loom 1.17.19 + sponge-mixin） | 若 AP 在 JDK 25 下报错，构建失败 | 保持 release 21 不改变 AP 运行 JDK；如失败，优先报告宿主（可能需要 JDK 21 / foojay 自动下载）；不要手改 wrapper 或禁用 refmap |
| R9 | 用户之后**改名**时遗漏同步点 | modid/命令/翻译/配置键不一致，翻译失效或命令找不到 | 见 §6.2 清单，B/C 在 README 中保留该清单 |
| R10 | C 改动 `carpet-addon.mixins.json` 时误写 `JAVA_25` 或包名不一致 | Mixin 配置加载失败 | 固定 `JAVA_21`，`package` 必须等于 `com.example.carpetaddon.mixin` |
| R11 | scaffold 生成 `settings.gradle` 自带 `pluginManagement` 仓库被误改 | loom 插件无法解析 | B 不改 `settings.gradle`（除非确认需要） |

### 6.2 假设

- 本机 `C:\Program Files\Java\jdk-25.0.4.1` 存在且可执行（用户已确认）；`JAVA_HOME` 未设置不影响 Gradle toolchain 探测（scaffold 的 toolchain 配置由 Gradle 自动定位；若 Gradle 找不到，检查 `org.gradle.java.installations.paths` 是否需由 B 写入 `gradle.properties`——这属于环境问题，优先报告宿主）。
- 用户的“编译通过即可”意味着不启动服务器/客户端；`mc_gradle runServer`/`runClient` 不在验收范围。
- Carpet 1.21.11 分支源码（commit `234274ee47b52da1917e8abaf4e1e79b09427ee7`，2026-03-26）与 maven 上 `1.21.11-1.4.194+v260107` 的 API 一致；以 maven 工件为准，源码仅作签名核对依据。
- `mc_scaffold` 生成的 `main` 入口类名为 `CarpetAddonMod`、包名 `com.example.carpetaddon`（由 `name`/`packageName` 推导，预期值；B 以实际生成为准并在必要时改名）。
- 无客户端专属代码：主入口用 `main`，Mixin 目标在 common 包，故 `environment` 保持 `*`，不注册 client 入口。

### 6.3 用户之后改名需同步的位置清单

将占位名（`carpet-addon` / `carpetaddon` / `Carpet Addon` / `com.example.carpetaddon` / `CarpetAddon*` / `carpetaddon$*`）替换为正式名时，逐项核对：

1. `settings.gradle`：`rootProject.name`（决定 jar 名）。
2. `gradle.properties`：`mod_version`、`maven_group`、`archives_base_name`（若模板有）。
3. `build.gradle`：`version`、`group`（若硬编码）以及 `build/libs/carpet-addon-*.jar` 的预期文件名校验。
4. `src/main/resources/fabric.mod.json`：`id`、`name`、`description`、`entrypoints.main` 的类路径、`mixins` 的文件名。
5. 资源目录：`assets/carpet-addon/lang/*.json` → `assets/<new-modid>/lang/*.json`；`carpet-addon.mixins.json` 文件名 → `<new-modid>.mixins.json`。
6. `fabric.mod.json` 的 `mixins` 与 `carpet-addon.mixins.json` 里的 `package`（若改 Java 包）。
7. Java 包/目录：`src/main/java/com/example/carpetaddon/**` 的目录名与所有 `package`/`import` 语句。
8. 类名：`CarpetAddonMod`、`CarpetAddonExtension`、`CarpetAddonSettings`、`CarpetAddonCommand`、`ItemStackMixin`（改类名时同步 `fabric.mod.json` 与 mixins json）。
9. `CarpetAddonMod.MOD_ID`（决定翻译资源路径与 `FabricLoader.getModContainer(...)` 查找的 modid）。
10. `CarpetAddonExtension.MANAGER_ID = "carpetaddon"`（决定 `/carpetaddon` 命令名、磁盘文件 `<world>/<id>.conf` 与 `<config>/carpet/default_<id>.conf`、所有翻译 key 前缀）与 `FANCY_NAME`。
11. 两份 lang 文件内**所有** key 的前缀 `carpetaddon.` → `<new-manager-id>.`。
12. 命令字面量 `hello`（若改名）、`CarpetAddonCommand` 中 `MANAGER_ID` 的引用。
13. Mixin 注入处理器方法名 `carpetaddon$onGetCount`（仅可读性，非必须）。
14. `README.md`、`PLAN.md` 中的名称与命令示例。
15. 已生成的运行期配置文件：旧世界目录下的 `carpetaddon.conf` 与 `config/carpet/default_carpetaddon.conf` 不会自动改名，需手动迁移或让用户重新生成（改名后旧配置不再被读取）。
16. 若改 `java` 包名但**不改** modid，注意 `assets/<modid>/lang/` 用的是 modid 而非包名；反之若只改 modid，翻译资源目录和 `MOD_ID` 要改，`MANAGER_ID` 可独立保留或一并改（两者是不同概念：modid = `carpet-addon`，manager id = `carpetaddon`）。

---

## 7. 来源与核实记录（核实日期：2026-12-20）

- Carpet 1.21.11 分支（commit `234274ee47b52da1917e8abaf4e1e79b09427ee7`，2026-03-26，作者 altrisi）：<https://github.com/gnembon/fabric-carpet/tree/1.21.11>
  - `src/main/java/carpet/CarpetExtension.java`（包名 `carpet`、全部默认方法、`registerCommands(dispatcher, buildContext)`、`canHasTranslations(String)`）<https://raw.githubusercontent.com/gnembon/fabric-carpet/1.21.11/src/main/java/carpet/CarpetExtension.java>
  - `src/main/java/carpet/CarpetServer.java`（`manageExtension`、`onGameStarted` 先 parse、`registerCarpetCommands` 先注册各 manager 命令再调扩展 `registerCommands`、`forEachManager` 收集 `extensionSettingsManager()`）<https://raw.githubusercontent.com/gnembon/fabric-carpet/1.21.11/src/main/java/carpet/CarpetServer.java>
  - `src/main/java/carpet/api/settings/SettingsManager.java`（构造 `SettingsManager(String, String, String)`；`parseSettingsClass`；`registerCommand` 注册 `literal(identifier)` 及其 `list`/`removeDefault`/`setDefault`/`argument("rule", word)` 子节点；conf 路径 `<world>/<identifier>.conf` 与 `config/carpet/default_<identifier>.conf`）<https://raw.githubusercontent.com/gnembon/fabric-carpet/1.21.11/src/main/java/carpet/api/settings/SettingsManager.java>
  - `src/main/java/carpet/api/settings/Rule.java`（`categories`/`options`/`strict`/`appSource`/`validators`/`conditions`，无旧 desc/category/extra）
  - `src/main/java/carpet/api/settings/RuleCategory.java`（BUGFIX、SURVIVAL、CREATIVE、EXPERIMENTAL、OPTIMIZATION、FEATURE、COMMAND、TNT、DISPENSER、SCARPET、CLIENT）
  - `src/main/java/carpet/api/settings/RuleHelper.java`（`translatedName`/`translatedDescription`/`translatedCategory` 用 `TranslationKeys` 的格式化模式）
  - `src/main/java/carpet/utils/TranslationKeys.java`（`%s.rule.%s.desc`、`%s.rule.%s.name`、`%s.rule.%s.extra.` 前缀、`%s.category.%s`）
  - `gradle.properties`（`minecraft_version=1.21.11`、`loader_version=0.18.2`、`fabric_version=0.134.0+1.21.9`、`mod_version=1.4.194`）<https://raw.githubusercontent.com/gnembon/fabric-carpet/1.21.11/gradle.properties>
  - `src/main/resources/fabric.mod.json`（id `carpet`、入口 `server`/`client` 指向 `carpet.CarpetServer::onGameStarted`、`depends`：`minecraft: 1.21.11`、`fabricloader: >=0.18.2`、`java: >=21`）<https://raw.githubusercontent.com/gnembon/fabric-carpet/1.21.11/src/main/resources/fabric.mod.json>
- Carpet maven 元数据（存在 `1.21.11-1.4.194+v260107`，`latest`/`release` 为 `26.4+v261209`）：<https://masa.dy.fi/maven/carpet/fabric-carpet/maven-metadata.xml>
- Brigadier：`CommandDispatcher.register` 通过 `root.addChild(build)` 合并同名根字面量（`CommandNode#merge` 仅在 newNode 定义了 command 时替换，子节点合并）；Fabric Wiki “Creating Commands” 说明可对同一 literal 多次注册新增分支：<https://github.com/Mojang/brigadier>、<https://github.com/Mojang/brigadier/issues/32>、<https://wiki.fabricmc.net/tutorial:commands>
- 未能在线核对、留给 B/C/D 的条目：`fabric.mod.json` 中 scaffold 实际版本号、`CommandSourceStack#sendSuccess` 的具体签名、`ItemStack#getCount()` 在 1.21.11 mojmap 中的存在性（用 §5.2-4 的 javap/refmap 核对）。
