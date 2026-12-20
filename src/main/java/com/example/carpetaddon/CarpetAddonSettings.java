package com.example.carpetaddon;

import carpet.api.settings.Rule;
import carpet.api.settings.RuleCategory;

/**
 * Carpet Addon 的示例规则集合。
 * 规则名 = 字段名，会出现在 /carpetaddon、carpetaddon.conf 与翻译 key 中。
 */
public class CarpetAddonSettings {
    /** 自定义类别（翻译 key: carpetaddon.category.example） */
    public static final String CATEGORY_EXAMPLE = "example";

    /** 示例 boolean 规则：选项 true/false 由 Carpet 自动推断 */
    @Rule(categories = {CATEGORY_EXAMPLE, RuleCategory.FEATURE})
    public static boolean enableExampleFeature = true;

    /** 示例 int 规则：strict 规则必须给 options */
    @Rule(categories = {CATEGORY_EXAMPLE}, options = {"1", "2", "4", "8"}, strict = true)
    public static int exampleFeatureLimit = 4;
}
