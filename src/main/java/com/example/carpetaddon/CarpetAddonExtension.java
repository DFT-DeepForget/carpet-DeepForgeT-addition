package com.example.carpetaddon;

import carpet.CarpetExtension;
import carpet.CarpetServer;
import com.example.carpetaddon.fakeplayer.FakePlayerMessages;
import com.example.carpetaddon.quickcraft.QuickCraftAutoCraftServer;
import com.example.carpetaddon.quickcraft.QuickCraftEntityPlacementServer;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * Carpet 扩展：把规则注册进 Carpet 主设置管理器（/carpet 下可见），并加载翻译。
 */
public class CarpetAddonExtension implements CarpetExtension {
    /** 显示名（/carpet 输出中显示） */
    public static final String FANCY_NAME = "DeepForgeT's Carpet Addition (DFT)";

    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final Type TRANSLATION_MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    public static String modVersion() {
        return FabricLoader.getInstance().getModContainer(CarpetAddon.MOD_ID)
                .map(m -> m.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    @Override
    public void onGameStarted() {
        // 由 Carpet 在游戏启动、世界加载前调用（Carpet 的 server/client 入口晚于我们的 main 入口）
        FakePlayerMessages.clear();
        // 与 Carpet Org Addition 相同：并入 Carpet 主设置管理器，规则出现在 /carpet 下
        CarpetServer.settingsManager.parseSettingsClass(CarpetAddonSettings.class);
    }

    @Override
    public void onServerLoaded(MinecraftServer server) {
        FakePlayerMessages.attachServer(server);
        InventorySync.reset();
    }

    @Override
    public void onTick(MinecraftServer server) {
        InventorySync.tick(server);
    }

    @Override
    public void onServerClosed(MinecraftServer server) {
        FakePlayerMessages.clear();
        InventorySync.reset();
        QuickCraftEntityPlacementServer.clearAll();
        QuickCraftAutoCraftServer.clearAll();
    }

    @Override
    public String version() {
        return modVersion();
    }

    @Override
    public Map<String, String> canHasTranslations(String lang) {
        // 资源路径必须用 modid（carpet-addon）；规则 key 前缀是主管理器的 "carpet"
        String path = "assets/" + CarpetAddon.MOD_ID + "/lang/" + lang + ".json";
        try (InputStream in = CarpetAddonExtension.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                return Collections.emptyMap();
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                Map<String, String> translations = GSON.fromJson(reader, TRANSLATION_MAP_TYPE);
                return translations != null ? translations : Collections.emptyMap();
            }
        } catch (Exception e) {
            CarpetAddon.LOGGER.warn("Failed to load translations from {}", path, e);
            return Collections.emptyMap();
        }
    }
}
