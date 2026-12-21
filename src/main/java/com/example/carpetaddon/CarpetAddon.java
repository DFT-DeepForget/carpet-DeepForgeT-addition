package com.example.carpetaddon;

import carpet.CarpetServer;
import com.example.carpetaddon.quickcraft.QuickCraftAutoCraft;
import com.example.carpetaddon.quickcraft.QuickCraftEntityPlacement;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Carpet Addon 主入口（ModInitializer，main 入口）。
 * Carpet 官方要求：扩展必须在 ModInitializer 里注册，不要用 mixin 注入 Carpet 的注册逻辑。
 * 仅注册 main 入口，不注册 client 入口，无客户端专属代码。
 */
public class CarpetAddon implements ModInitializer {
    // [mc:fields]
    public static final String MOD_ID = "carpet-addon";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        // QuickCraft 轻松放置实体协议（payload 通道与接收器必须在启动阶段注册）
        QuickCraftEntityPlacement.register();
        // 服务端自动合成协议（船 / 矿车等，客户端配合开关 quickCraftAutoCraft）
        QuickCraftAutoCraft.register();
        CarpetServer.manageExtension(new CarpetAddonExtension());
        LOGGER.info("carpet-addon enabled");
        // [mc:init]
    }
}
