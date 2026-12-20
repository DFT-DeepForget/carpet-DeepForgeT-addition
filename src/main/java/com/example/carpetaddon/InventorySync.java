package com.example.carpetaddon;

import carpet.CarpetServer;
import carpet.patches.EntityPlayerMPFake;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
 *
 * <p>线程：物品栏/菜单的状态必须在主线程读取，所以快照始终在主线程生成；
 * {@code inventorySyncAsync} 开启时，只有定期兜底同步的“发送”交给单独的后台线程
 * （Netty 写包本身是线程安全的，实际编码本来就在网络线程完成）。即时同步仍在主线程发送，
 * 避免与后续原版更新包乱序导致状态回退。</p>
 */
public final class InventorySync {
    private InventorySync() {
    }

    private static int tickCounter;

    // 同一游戏刻内对同一玩家的即时同步合并为一次
    private static int lastSyncTick = Integer.MIN_VALUE;
    private static final Set<UUID> SYNCED_THIS_TICK = new HashSet<>();

    // 后台发包线程（单线程、守护线程；空闲时不占用 CPU）
    private static final ExecutorService ASYNC_SENDER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "carpet-addon-inventory-sync");
        thread.setDaemon(true);
        return thread;
    });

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
            sendMenu(player, player.inventoryMenu, true);
            // 正在打开的容器（如果有）
            if (player.containerMenu != player.inventoryMenu) {
                sendMenu(player, player.containerMenu, true);
            }
        }
    }

    /**
     * 玩家操作容器/物品栏后立即同步当前界面（ContainerSyncMixin 调用）。
     * 同一刻内同一玩家只同步一次；只处理真实玩家；走主线程原版同步。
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
        // 即时同步保持在主线程发送，保证与原版更新包的发送顺序一致
        player.containerMenu.sendAllDataToRemote();
    }

    /** 把该玩家的物品栏完整内容重新同步到其客户端 */
    public static void sync(ServerPlayer player) {
        player.inventoryMenu.sendAllDataToRemote();
    }

    /**
     * 同步一个菜单。
     * {@code allowAsync} 为 true 且开启了 inventorySyncAsync 时：
     * 主线程生成物品快照并构建完整内容包，实际发送交给后台线程；否则直接在主线程调用原版同步。
     */
    private static void sendMenu(ServerPlayer player, AbstractContainerMenu menu, boolean allowAsync) {
        if (!allowAsync || !CarpetAddonSettings.inventorySyncAsync) {
            menu.sendAllDataToRemote();
            return;
        }
        // 快照必须在主线程生成：复制物品与光标物品，并递增菜单状态号（与原版 sendAllDataToRemote 一致）
        List<ItemStack> items = new ArrayList<>(menu.getItems().size());
        for (ItemStack stack : menu.getItems()) {
            items.add(stack.copy());
        }
        ItemStack carried = menu.getCarried().copy();
        int stateId = menu.incrementStateId();
        ClientboundContainerSetContentPacket packet =
                new ClientboundContainerSetContentPacket(menu.containerId, stateId, items, carried);
        ASYNC_SENDER.execute(() -> {
            try {
                // ServerCommonPacketListenerImpl.send 是线程安全的（内部走 Netty eventLoop 排队）
                player.connection.send(packet);
            } catch (Throwable ignored) {
                // 玩家已断开等情况：直接忽略
            }
        });
    }
}
