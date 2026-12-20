package com.yiyihehe.quickcraft.litematica;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * QuickCraft 轻松放置实体的跨端线协议（服务端侧副本，MC 1.21.11 / mojmap）。
 *
 * <p>包名、类名与 record 布局必须与 QuickCraft 客户端模组保持一致：
 * Fabric 在单人游戏里让客户端与集成服务端共用同一个 payload 注册表，
 * 解码出来的实例必须是 QuickCraft 客户端处理函数期待的那个类，
 * 否则要么通道重复注册，要么接收端类型转换失败。
 *
 * <p>线协议字段顺序对照（PROTOCOL_VERSION = 2）：
 * <ul>
 *   <li>{@code quickcraft:entity_place_hello} — 客户端 → 服务端：版本、特性位、NBT 上限</li>
 *   <li>{@code quickcraft:entity_place_capability} — 服务端 → 客户端：版本、是否启用、reach、NBT 上限、特性位、会话 token</li>
 *   <li>{@code quickcraft:entity_place_request} — 客户端 → 服务端：token、nonce、维度、坐标、实体类型、投影区名、索引、朝向、速度、创造跳过材料、实体 NBT</li>
 *   <li>{@code quickcraft:entity_place_result} — 服务端 → 客户端：nonce、状态码、实体 UUID、消息 key</li>
 * </ul>
 *
 * <p>来源：Carpet-FGA-Addition（MIT License, Copyright (c) 2026 halfkite）与 QuickCraft（MIT License）
 * 的协议定义，按本附属的 MC 1.21.11 mojmap 目标固定，去掉多版本预处理分支。
 */
public final class QuickLitematicaEntityPlacementPayloads {
    public static final int PROTOCOL_VERSION = 2;
    public static final int CLIENT_FEATURES = 0;
    public static final int MAX_CLIENT_NBT_BYTES = 262_144;

    private QuickLitematicaEntityPlacementPayloads() {
    }

    public record HelloPayload(int version, int features, int maxNbtBytes) implements CustomPacketPayload {
        public static final Type<HelloPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("quickcraft", "entity_place_hello"));
        public static final StreamCodec<FriendlyByteBuf, HelloPayload> CODEC =
                CustomPacketPayload.codec(HelloPayload::write, HelloPayload::new);

        public HelloPayload(FriendlyByteBuf buffer) {
            this(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(version);
            buffer.writeVarInt(features);
            buffer.writeVarInt(maxNbtBytes);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record CapabilityPayload(
            int version,
            boolean enabled,
            double reach,
            int maxNbtBytes,
            int features,
            String sessionToken
    ) implements CustomPacketPayload {
        public static final Type<CapabilityPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("quickcraft", "entity_place_capability"));
        public static final StreamCodec<FriendlyByteBuf, CapabilityPayload> CODEC =
                CustomPacketPayload.codec(CapabilityPayload::write, CapabilityPayload::new);

        public CapabilityPayload(FriendlyByteBuf buffer) {
            this(buffer.readVarInt(), buffer.readBoolean(), buffer.readDouble(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readUtf(128));
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(version);
            buffer.writeBoolean(enabled);
            buffer.writeDouble(reach);
            buffer.writeVarInt(maxNbtBytes);
            buffer.writeVarInt(features);
            buffer.writeUtf(sessionToken, 128);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record RequestPayload(
            String sessionToken,
            long nonce,
            Identifier dimension,
            Vec3 target,
            Identifier entityType,
            String region,
            int entityIndex,
            float yaw,
            float pitch,
            Vec3 velocity,
            boolean creativeMaterialBypass,
            CompoundTag entityNbt
    ) implements CustomPacketPayload {
        public static final Type<RequestPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("quickcraft", "entity_place_request"));
        public static final StreamCodec<FriendlyByteBuf, RequestPayload> CODEC =
                CustomPacketPayload.codec(RequestPayload::write, RequestPayload::new);

        public RequestPayload(FriendlyByteBuf buffer) {
            this(buffer.readUtf(128), buffer.readLong(), buffer.readIdentifier(), readVec3(buffer),
                    buffer.readIdentifier(), buffer.readUtf(256), buffer.readVarInt(), buffer.readFloat(),
                    buffer.readFloat(), readVec3(buffer), buffer.readBoolean(), buffer.readNbt());
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(sessionToken, 128);
            buffer.writeLong(nonce);
            buffer.writeIdentifier(dimension);
            writeVec3(buffer, target);
            buffer.writeIdentifier(entityType);
            buffer.writeUtf(region, 256);
            buffer.writeVarInt(entityIndex);
            buffer.writeFloat(yaw);
            buffer.writeFloat(pitch);
            writeVec3(buffer, velocity);
            buffer.writeBoolean(creativeMaterialBypass);
            buffer.writeNbt(entityNbt);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record ResultPayload(long nonce, String status, String entityUuid, String messageKey)
            implements CustomPacketPayload {
        public static final Type<ResultPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("quickcraft", "entity_place_result"));
        public static final StreamCodec<FriendlyByteBuf, ResultPayload> CODEC =
                CustomPacketPayload.codec(ResultPayload::write, ResultPayload::new);

        public ResultPayload(FriendlyByteBuf buffer) {
            this(buffer.readLong(), buffer.readUtf(64), buffer.readUtf(64), buffer.readUtf(256));
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeLong(nonce);
            buffer.writeUtf(status, 64);
            buffer.writeUtf(entityUuid, 64);
            buffer.writeUtf(messageKey, 256);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    private static void writeVec3(FriendlyByteBuf buffer, Vec3 value) {
        buffer.writeDouble(value.x);
        buffer.writeDouble(value.y);
        buffer.writeDouble(value.z);
    }

    private static Vec3 readVec3(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }
}
