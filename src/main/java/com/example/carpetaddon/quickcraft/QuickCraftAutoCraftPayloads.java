package com.example.carpetaddon.quickcraft;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端自动合成协议（DFT 自有通道，命名空间 {@code carpet-addon}）。
 *
 * <p>这是"需要本附属服务端配合"的功能：只有装了 DFT 且开启 {@code quickCraftAutoCraft}
 * 规则的服务端才会回 {@code craft_capability}（enabled=true）；原版服务端或没开规则时
 * 客户端收不到能力包，就完全不发起请求。
 *
 * <p>五条通道（{@code PROTOCOL_VERSION = 2}）：
 * <ul>
 *   <li>{@code carpet-addon:craft_hello} — 客户端 → 服务端：版本、单次请求最多合成次数</li>
 *   <li>{@code carpet-addon:craft_capability} — 服务端 → 客户端：版本、是否启用、单次上限、冷却刻数、会话 token</li>
 *   <li>{@code carpet-addon:craft_request} — 客户端 → 服务端：token、nonce、目标物品 ID、合成次数</li>
 *   <li>{@code carpet-addon:craft_result} — 服务端 → 客户端：nonce、状态码、实际合成次数、消息 key</li>
 *   <li>{@code carpet-addon:craft_missing} — 服务端 → 客户端：nonce、缺失原料候选物品 ID 列表（NO_MATERIAL 时给出，供客户端从潜影盒里取）</li>
 * </ul>
 *
 * <p>服务端只接受白名单（{@code quickCraftAutoCraftWhitelist}）里的物品，并强制校验
 * 原版配方与背包材料；客户端只报"想要什么物品、做几次"，不带材料清单。
 */
public final class QuickCraftAutoCraftPayloads {
    public static final int PROTOCOL_VERSION = 2;
    public static final int MAX_CRAFTS_PER_REQUEST = 64;
    public static final int REQUEST_COOLDOWN_TICKS = 2;

    private QuickCraftAutoCraftPayloads() {
    }

    public record HelloPayload(int version, int maxCraftsPerRequest) implements CustomPacketPayload {
        public static final Type<HelloPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("carpet-addon", "craft_hello"));
        public static final StreamCodec<FriendlyByteBuf, HelloPayload> CODEC =
                CustomPacketPayload.codec(HelloPayload::write, HelloPayload::new);

        public HelloPayload(FriendlyByteBuf buffer) {
            this(buffer.readVarInt(), buffer.readVarInt());
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(version);
            buffer.writeVarInt(maxCraftsPerRequest);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record CapabilityPayload(
            int version,
            boolean enabled,
            int maxCraftsPerRequest,
            int cooldownTicks,
            String sessionToken
    ) implements CustomPacketPayload {
        public static final Type<CapabilityPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("carpet-addon", "craft_capability"));
        public static final StreamCodec<FriendlyByteBuf, CapabilityPayload> CODEC =
                CustomPacketPayload.codec(CapabilityPayload::write, CapabilityPayload::new);

        public CapabilityPayload(FriendlyByteBuf buffer) {
            this(buffer.readVarInt(), buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readUtf(128));
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(version);
            buffer.writeBoolean(enabled);
            buffer.writeVarInt(maxCraftsPerRequest);
            buffer.writeVarInt(cooldownTicks);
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
            Identifier itemId,
            int count
    ) implements CustomPacketPayload {
        public static final Type<RequestPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("carpet-addon", "craft_request"));
        public static final StreamCodec<FriendlyByteBuf, RequestPayload> CODEC =
                CustomPacketPayload.codec(RequestPayload::write, RequestPayload::new);

        public RequestPayload(FriendlyByteBuf buffer) {
            this(buffer.readUtf(128), buffer.readLong(), buffer.readIdentifier(), buffer.readVarInt());
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(sessionToken, 128);
            buffer.writeLong(nonce);
            buffer.writeIdentifier(itemId);
            buffer.writeVarInt(count);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record ResultPayload(long nonce, String status, int crafted, String messageKey)
            implements CustomPacketPayload {
        public static final Type<ResultPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("carpet-addon", "craft_result"));
        public static final StreamCodec<FriendlyByteBuf, ResultPayload> CODEC =
                CustomPacketPayload.codec(ResultPayload::write, ResultPayload::new);

        public ResultPayload(FriendlyByteBuf buffer) {
            this(buffer.readLong(), buffer.readUtf(64), buffer.readVarInt(), buffer.readUtf(256));
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeLong(nonce);
            buffer.writeUtf(status, 64);
            buffer.writeVarInt(crafted);
            buffer.writeUtf(messageKey, 256);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /**
     * 合成失败（NO_MATERIAL）时服务端告诉客户端"缺哪几种原料"，客户端据此决定从潜影盒里取什么。
     * 每个原料给出若干等价的候选物品 ID（例如木板可以是任意木材），客户端只要从潜影盒里取到其中任意一个即可。
     */
    public record MissingPayload(long nonce, List<Identifier> items) implements CustomPacketPayload {
        public static final int MAX_ITEMS = 32;
        public static final Type<MissingPayload> ID = new Type<>(
                Identifier.fromNamespaceAndPath("carpet-addon", "craft_missing"));
        public static final StreamCodec<FriendlyByteBuf, MissingPayload> CODEC =
                CustomPacketPayload.codec(MissingPayload::write, MissingPayload::new);

        public MissingPayload(FriendlyByteBuf buffer) {
            this(buffer.readLong(), readItems(buffer));
        }

        private static List<Identifier> readItems(FriendlyByteBuf buffer) {
            int size = buffer.readVarInt();
            if (size < 0 || size > 4096) {
                throw new io.netty.handler.codec.DecoderException("craft_missing item count out of range: " + size);
            }
            List<Identifier> items = new ArrayList<>(Math.min(size, MAX_ITEMS));
            // 多出来的条目也读掉，保证缓冲区对齐；只保留前 MAX_ITEMS 个
            for (int i = 0; i < size; i++) {
                Identifier id = buffer.readIdentifier();
                if (i < MAX_ITEMS) {
                    items.add(id);
                }
            }
            return items;
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeLong(nonce);
            List<Identifier> safe = items == null ? List.of() : items;
            int size = Math.min(MAX_ITEMS, safe.size());
            buffer.writeVarInt(size);
            for (int i = 0; i < size; i++) {
                buffer.writeIdentifier(safe.get(i));
            }
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

}
