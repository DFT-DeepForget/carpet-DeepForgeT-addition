package com.example.carpetaddon;

import carpet.api.settings.Rule;
import carpet.api.settings.RuleCategory;

/**
 * Carpet Addon 的示例规则集合。
 * 规则名 = 字段名，会出现在 /carpetaddon、carpetaddon.conf 与翻译 key 中。
 */
public class CarpetAddonSettings {
    /** 本附属的独立分类（显示名 DFT，翻译 key: carpetaddon.category.dft） */
    public static final String CATEGORY_DFT = "dft";
    /** 自定义类别（翻译 key: carpetaddon.category.example） */
    public static final String CATEGORY_EXAMPLE = "example";

    /** “假的 / 由 xxx 召唤”标记的显示方式（命令中用 tooltip / inline） */
    public enum FakePlayerMessageMode {
        /** 鼠标悬停在假人名字上显示 */
        TOOLTIP,
        /** 直接拼接在消息文本后面 */
        INLINE
    }

    /** 示例 boolean 规则：选项 true/false 由 Carpet 自动推断 */
    @Rule(categories = {CATEGORY_DFT, CATEGORY_EXAMPLE, RuleCategory.FEATURE})
    public static boolean enableExampleFeature = true;

    /** 示例 int 规则：strict 规则必须给 options */
    @Rule(categories = {CATEGORY_DFT, CATEGORY_EXAMPLE}, options = {"1", "2", "4", "8"}, strict = true)
    public static int exampleFeatureLimit = 4;

    /**
     * 给 Carpet 假人的加入/退出消息加上“假的 / 由 xxx 召唤”标记。
     * 是否加入/退出消息仍走原版广播（multiplayer.player.joined / multiplayer.player.left）。
     */
    @Rule(categories = {CATEGORY_DFT, CATEGORY_EXAMPLE, RuleCategory.FEATURE})
    public static boolean fakePlayerJoinLeaveMessage = true;

    /** 上述标记的显示方式：tooltip（悬停）或 inline（直接拼接在消息后） */
    @Rule(categories = {CATEGORY_DFT, CATEGORY_EXAMPLE, RuleCategory.FEATURE})
    public static FakePlayerMessageMode fakePlayerJoinLeaveMessageMode = FakePlayerMessageMode.TOOLTIP;
}
