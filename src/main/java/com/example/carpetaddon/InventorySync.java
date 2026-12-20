package com.example.carpetaddon;

import carpet.patches.EntityPlayerMPFake;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 物品栏同步（仅服务端）。
 *
 * <p>定期调用原版 {@code inventoryMenu.sendAllDataToRemote()}，通过原版
 * {@code ClientboundContainerSetContentPacket}（containerId 0）把玩家物品栏的完整内容
 * 重新发给客户端，修复服务端与客户端物品栏数据不一致。客户端无需安装本模组。</p>
 *
 * <p>开销：每 {@code inventorySyncInterval} 刻（默认 100 刻 = 5 秒）为每个在线真实玩家发送一个物品栏内容包，
 * 其余刻只做一次判断。Carpet 假人没有客户端，会被跳过。</p>
 */
public final class InventorySync {
    private InventorySync() {
    }

    private static int tickCounter;

    public static void reset() {
        tickCounter = 0;
    }

    /** 由 CarpetExtension.onTick 调用（每游戏刻一次，Tick 开始时） */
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
            sync(player);
        }
    }

    /** 把该玩家的物品栏完整内容重新同步到其客户端 */
    public static void sync(ServerPlayer player) {
        player.inventoryMenu.sendAllDataToRemote();
    }
}
