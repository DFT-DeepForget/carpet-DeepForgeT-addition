package com.example.carpetaddon;

import carpet.CarpetExtension;
import carpet.api.settings.SettingsManager;
import com.example.carpetaddon.command.CarpetAddonCommand;
import com.example.carpetaddon.fakeplayer.FakePlayerMessages;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * Carpet 扩展：注册自建 SettingsManager、命令与翻译资源。
 */
public class CarpetAddonExtension implements CarpetExtension {
    /** manager identifier：命令名 / 翻译 key 前缀 / 配置文件名的前缀 */
    public static final String MANAGER_ID = "carpetaddon";
    /** 显示名（/carpetaddon 输出中显示），DFT 为简称 */
    public static final String FANCY_NAME = "DeepForgeT's Carpet Addition (DFT)";

    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final Type TRANSLATION_MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    private static final SettingsManager MANAGER = new SettingsManager(modVersion(), MANAGER_ID, FANCY_NAME);

    private static String modVersion() {
        return FabricLoader.getInstance().getModContainer(CarpetAddon.MOD_ID)
                .map(m -> m.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    @Override
    public void onGameStarted() {
        // 由 Carpet 在游戏启动、世界加载前调用（Carpet 的 server/client 入口晚于我们的 main 入口）
        FakePlayerMessages.clear();
        MANAGER.parseSettingsClass(CarpetAddonSettings.class);
    }

    @Override
    public void onServerClosed(MinecraftServer server) {
        FakePlayerMessages.clear();
    }

    @Override
    public SettingsManager extensionSettingsManager() {
        // Carpet 负责 attachServer、注册 /carpetaddon 命令、读写 carpetaddon.conf
        return MANAGER;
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
        // 资源路径必须用 modid（carpet-addon），不是 manager id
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
