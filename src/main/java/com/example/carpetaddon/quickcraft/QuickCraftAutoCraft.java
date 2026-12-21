package com.example.carpetaddon.quickcraft;

import com.example.carpetaddon.CarpetAddon;
import com.example.carpetaddon.quickcraft.QuickCraftAutoCraftPayloads.CapabilityPayload;
import com.example.carpetaddon.quickcraft.QuickCraftAutoCraftPayloads.HelloPayload;
import com.example.carpetaddon.quickcraft.QuickCraftAutoCraftPayloads.MissingPayload;
import com.example.carpetaddon.quickcraft.QuickCraftAutoCraftPayloads.RequestPayload;
import com.example.carpetaddon.quickcraft.QuickCraftAutoCraftPayloads.ResultPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 服务端自动合成协议的注册（主入口调用）。
 *
 * <p>通道：{@code carpet-addon:craft_hello} / {@code craft_request}（客户端 → 服务端），
 * {@code carpet-addon:craft_capability} / {@code craft_result}（服务端 → 客户端）。
 * 只有开启 {@code quickCraftAutoCraft} 的服务端才会在能力包里回 {@code enabled=true}，
 * 客户端必须收到该能力包才能使用自动合成 —— 也就是这个功能必须由装了本附属的服务端配合。
 *
 * <p>与实体轻松放置协议一样，服务端只在主线程处理请求。
 */
public final class QuickCraftAutoCraft {
    private QuickCraftAutoCraft() {
    }

    public static void register() {
        registerType(PayloadTypeRegistry.playC2S(), HelloPayload.ID, HelloPayload.CODEC);
        registerType(PayloadTypeRegistry.playC2S(), RequestPayload.ID, RequestPayload.CODEC);
        registerType(PayloadTypeRegistry.playS2C(), CapabilityPayload.ID, CapabilityPayload.CODEC);
        registerType(PayloadTypeRegistry.playS2C(), ResultPayload.ID, ResultPayload.CODEC);
        registerType(PayloadTypeRegistry.playS2C(), MissingPayload.ID, MissingPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(HelloPayload.ID, (payload, context) ->
                context.server().execute(() ->
                        QuickCraftAutoCraftServer.handleHello(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(RequestPayload.ID, (payload, context) ->
                context.server().execute(() ->
                        QuickCraftAutoCraftServer.handleRequest(context.player(), payload)));

        // DISCONNECT 在网络线程回调，会话表在主线程读写：切回主线程再清
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> QuickCraftAutoCraftServer.clear(handler.player)));
    }

    private static <B extends FriendlyByteBuf, T extends CustomPacketPayload> void registerType(
            PayloadTypeRegistry<B> registry,
            CustomPacketPayload.Type<T> id,
            StreamCodec<? super B, T> codec
    ) {
        try {
            registry.register(id, codec);
        } catch (IllegalArgumentException alreadyRegistered) {
            CarpetAddon.LOGGER.info("Craft payload {} is already registered; reusing the existing registration",
                    id.id());
        }
    }
}
