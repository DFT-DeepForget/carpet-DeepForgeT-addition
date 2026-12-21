package com.example.carpetaddon.quickcraft;

import com.example.carpetaddon.CarpetAddon;
import com.yiyihehe.quickcraft.litematica.QuickLitematicaEntityPlacementPayloads.CapabilityPayload;
import com.yiyihehe.quickcraft.litematica.QuickLitematicaEntityPlacementPayloads.HelloPayload;
import com.yiyihehe.quickcraft.litematica.QuickLitematicaEntityPlacementPayloads.RequestPayload;
import com.yiyihehe.quickcraft.litematica.QuickLitematicaEntityPlacementPayloads.ResultPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * QuickCraft 轻松放置实体协议的注册（主入口调用）。
 *
 * <p>四个通道：{@code quickcraft:entity_place_hello} / {@code entity_place_request}（客户端 → 服务端），
 * {@code entity_place_capability} / {@code entity_place_result}（服务端 → 客户端）。
 * 客户端不装本附属也能正常连服；只有装了 QuickCraft 且服务端开启
 * {@code quickCraftEasyPlaceEntities} 规则的客户端才会拦截实体右键并走这套协议。
 *
 * <p>服务端只在主线程处理请求；Fabric 的全局接收器默认仍在网络线程回调，
 * 因此这里显式切回 {@code context.server().execute(...)}。
 */
public final class QuickCraftEntityPlacement {
    private QuickCraftEntityPlacement() {
    }

    public static void register() {
        registerType(PayloadTypeRegistry.playC2S(), HelloPayload.ID, HelloPayload.CODEC);
        registerType(PayloadTypeRegistry.playC2S(), RequestPayload.ID, RequestPayload.CODEC);
        registerType(PayloadTypeRegistry.playS2C(), CapabilityPayload.ID, CapabilityPayload.CODEC);
        registerType(PayloadTypeRegistry.playS2C(), ResultPayload.ID, ResultPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(HelloPayload.ID, (payload, context) ->
                context.server().execute(() ->
                        QuickCraftEntityPlacementServer.handleHello(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(RequestPayload.ID, (payload, context) ->
                context.server().execute(() ->
                        QuickCraftEntityPlacementServer.handleRequest(context.player(), payload)));

        // 会话 token / nonce 记录跟随玩家连接，断开即清理
        // DISCONNECT 在网络线程回调，会话表在主线程读写：切回主线程再清
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> QuickCraftEntityPlacementServer.clear(handler.player)));
    }

    private static <B extends FriendlyByteBuf, T extends CustomPacketPayload> void registerType(
            PayloadTypeRegistry<B> registry,
            CustomPacketPayload.Type<T> id,
            StreamCodec<? super B, T> codec
    ) {
        try {
            registry.register(id, codec);
        } catch (IllegalArgumentException alreadyRegistered) {
            // 同一进程里已有人注册过这个通道：单人游戏的 QuickCraft 客户端，或者服务端同时装了提供同协议的模组。
            // 线协议与 payload 类名都和 QuickCraft 一致，复用已注册的那份即可。
            CarpetAddon.LOGGER.info("QuickCraft payload {} is already registered; reusing the existing registration",
                    id.id());
        }
    }
}
