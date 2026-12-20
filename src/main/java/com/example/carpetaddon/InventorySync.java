package com.example.carpetaddon;

import carpet.CarpetServer;
import carpet.patches.EntityPlayerMPFake;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 物品栏同步（仅服务端）。
 *
 * <p>两种触发方式：</p>
 * <ul>
 *   <li>即时同步：玩家在容器/物品栏里操作后（容器点击、关闭、合成、创造模式取物等），
 *       由 ContainerSyncMixin 调用 {@link #syncNow(ServerPlayer)}，立刻把当前界面的完整内容重新发给该玩家；</li>
 *   <li>兜底同步：每 {@code inventorySyncInterval} 刻（默认 100 刻 = 5 秒）给所有在线真实玩家重发一次物品栏
 *       （以及打开中的容器）内容。</li>
 * </ul>
 *
 * <p>使用原版同步包，客户端不需要安装本模组。Carpet 假人没有客户端，会被跳过。</p>
 */
public final class InventorySync {
    private InventorySync() {
    }

    private static int tickCounter;

    // 同一游戏刻内对同一玩家的即时同步合并为一次
    private static int lastSyncTick = Integer.MIN_VALUE;
    private static final Set<UUID> SYNCED_THIS_TICK = new HashSet<>();

    public static void reset() {
        tickCounter = 0;
        lastSyncTick = Integer.MIN_VALUE;
        SYNCED_THIS_TICK.clear();
    }

    /** 由 CarpetExtension.onTick 调用（兜底同步） */
    public static void tick(MinecraftServer server) {
        if (!CarpetAddonSettings.inventorySync) {
            tickCounter = 0;
            return;
        }
        int interval = Math.max(1, CarpetAddonSettings.inventorySyncInterval);
        if (++tickCounter < interval) {
            return;
        }
        tickCounter = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            // Carpet 假人没有客户端，无需同步，跳过以免白白构建数据包
            if (player instanceof EntityPlayerMPFake) {
                continue;
            }
            // 玩家物品栏
            player.inventoryMenu.sendAllDataToRemote();
            // 正在打开的容器（如果有）
            if (player.containerMenu != player.inventoryMenu) {
                player.containerMenu.sendAllDataToRemote();
            }
        }
    }

    /**
     * 玩家操作容器/物品栏后立即同步当前界面（ContainerSyncMixin 调用）。
     * 同一刻内同一玩家只同步一次；只处理真实玩家。
     */
    public static void syncNow(ServerPlayer player) {
        if (!CarpetAddonSettings.inventorySync) {
            return;
        }
        if (player instanceof EntityPlayerMPFake) {
            return;
        }
        MinecraftServer server = CarpetServer.minecraft_server;
        if (server == null) {
            return;
        }
        int tick = server.getTickCount();
        if (tick != lastSyncTick) {
            lastSyncTick = tick;
            SYNCED_THIS_TICK.clear();
        }
        if (!SYNCED_THIS_TICK.add(player.getUUID())) {
            return;
        }
        player.containerMenu.sendAllDataToRemote();
    }

    /** 把该玩家的物品栏完整内容重新同步到其客户端 */
    public static void sync(ServerPlayer player) {
        player.inventoryMenu.sendAllDataToRemote();
    }
}
