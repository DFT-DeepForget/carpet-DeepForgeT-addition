package com.example.carpetaddon;

import carpet.api.settings.Rule;

/**
 * Carpet Addon 的规则集合（并入 Carpet 主设置管理器，在 /carpet 下以 DFT 分类显示）。
 * 规则名 = 字段名，会出现在 /carpet、carpet.conf 与翻译 key 中（key 前缀 carpet.rule.<规则名>）。
 */
public class CarpetAddonSettings {
    /** 本附属的独立分类（显示名 DFT，翻译 key: carpet.category.dft） */
    public static final String CATEGORY_DFT = "dft";

    /** “假的 / 由 xxx 召唤”标记的显示方式（命令中用 tooltip / inline） */
    public enum FakePlayerMessageMode {
        /** 鼠标悬停在假人名字上显示 */
        TOOLTIP,
        /** 直接拼接在消息文本后面 */
        INLINE
    }

    /**
     * 给 Carpet 假人的加入/退出消息加上“假的 / 由 xxx 召唤”标记。
     * 是否加入/退出消息仍走原版广播（multiplayer.player.joined / multiplayer.player.left）。
     */
    @Rule(categories = {CATEGORY_DFT})
    public static boolean fakePlayerJoinLeaveMessage = true;

    /** 上述标记的显示方式：tooltip（悬停）或 inline（直接拼接在消息后） */
    @Rule(categories = {CATEGORY_DFT})
    public static FakePlayerMessageMode fakePlayerJoinLeaveMessageMode = FakePlayerMessageMode.TOOLTIP;

    /** 定期把玩家物品栏重新同步到客户端，修复服务端/客户端物品栏数据不一致（仅服务端生效） */
    @Rule(categories = {CATEGORY_DFT})
    public static boolean inventorySync = true;

    /** 物品栏同步间隔（游戏刻），默认 100 刻（5 秒） */
    @Rule(categories = {CATEGORY_DFT}, options = {"20", "40", "100", "200"})
    public static int inventorySyncInterval = 100;

    /** 定期兜底同步的发包放到后台线程（快照仍在主线程构建；即时同步仍在主线程） */
    @Rule(categories = {CATEGORY_DFT})
    public static boolean inventorySyncAsync = true;

    /**
     * QuickCraft 轻松放置实体：允许装了 QuickCraft 的客户端按投影右键放置实体。
     * 客户端只提交候选 NBT，服务端重新校验距离、实体类型、材料与碰撞，成功生成时才扣材料。
     */
    @Rule(categories = {CATEGORY_DFT})
    public static boolean quickCraftEasyPlaceEntities = false;

    /**
     * QuickCraft 自动合成：允许客户端请求服务端按原版工作台配方合成缺少的材料（船 / 矿车等）。
     * 只有开启本规则的服务端才会回应能力包，客户端没有服务端配合时不生效。
     */
    @Rule(categories = {CATEGORY_DFT})
    public static boolean quickCraftAutoCraft = false;

    /**
     * 自动合成白名单：逗号分隔列表，元素可以是 {@code *}（任意可合成物品）、完整物品 ID
     * （如 {@code minecraft:oak_boat}），或关键字（匹配物品路径后缀/片段，如 {@code boat}、{@code raft}、{@code minecart}）。
     */
    @Rule(categories = {CATEGORY_DFT}, options = {"[boat, raft, minecart]", "*"}, strict = false)
    public static String quickCraftAutoCraftWhitelist = "[boat, raft, minecart]";
}
