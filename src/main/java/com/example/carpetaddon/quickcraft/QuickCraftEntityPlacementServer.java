package com.example.carpetaddon.quickcraft;

import com.example.carpetaddon.CarpetAddonSettings;
import com.yiyihehe.quickcraft.litematica.QuickLitematicaEntityPlacementPayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * QuickCraft 轻松放置实体协议的服务端端点（规则 {@code quickCraftEasyPlaceEntities}）。
 *
 * <p>客户端只提交候选 NBT，服务端重新计算实体类型、材料、距离、碰撞和权限；
 * 客户端提供的材料描述不参与校验。所有请求都在服务端主线程处理。
 *
 * <p>来源：移植自 Carpet-FGA-Addition（MIT License, Copyright (c) 2026 halfkite）
 * 的 {@code QuickCraftEntityPlacementServer}，按 MC 1.21.11 的 mojmap 名称固定。
 */
public final class QuickCraftEntityPlacementServer {
    private static final double DEFAULT_REACH = 4.5D;
    private static final double MAX_REACH = 64.0D;
    private static final double MAX_SPEED = 4.0D;
    private static final int MAX_ENTITY_NBT_BYTES = 262_144;
    private static final int MAX_ENTITY_TREE_DEPTH = 8;
    private static final int MAX_ENTITY_TREE_SIZE = 16;
    private static final int REQUEST_COOLDOWN_TICKS = 2;
    private static final int MAX_NONCES = 64;
    private static final Map<UUID, Session> SESSIONS = new java.util.concurrent.ConcurrentHashMap<>();

    private QuickCraftEntityPlacementServer() {
    }

    public static void handleHello(ServerPlayer player, QuickLitematicaEntityPlacementPayloads.HelloPayload payload) {
        if (player == null) {
            return;
        }
        boolean compatible = payload.version() == QuickLitematicaEntityPlacementPayloads.PROTOCOL_VERSION;
        String token = UUID.randomUUID().toString();
        Session session = new Session(token, compatible && CarpetAddonSettings.quickCraftEasyPlaceEntities);
        // 重发 hello 不能清掉冷却/重放记录，否则客户端可以靠 hello 绕过 2 刻冷却并清空 nonce 记忆
        Session previous = SESSIONS.get(player.getUUID());
        if (previous != null) {
            session.nonces.addAll(previous.nonces);
            session.lastRequestTick = previous.lastRequestTick;
        }
        SESSIONS.put(player.getUUID(), session);
        double reach = placementReach(player);
        ServerPlayNetworking.send(player, new QuickLitematicaEntityPlacementPayloads.CapabilityPayload(
                QuickLitematicaEntityPlacementPayloads.PROTOCOL_VERSION,
                session.enabled,
                reach,
                Math.min(MAX_ENTITY_NBT_BYTES, Math.max(0, payload.maxNbtBytes())),
                0,
                token
        ));
    }

    public static void handleRequest(ServerPlayer player, QuickLitematicaEntityPlacementPayloads.RequestPayload payload) {
        if (player == null || payload == null) {
            return;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || !session.token.equals(payload.sessionToken())) {
            sendResult(player, payload.nonce(), "DISABLED", "");
            return;
        }
        long tick = player.level().getGameTime();
        if (!session.enabled || !CarpetAddonSettings.quickCraftEasyPlaceEntities) {
            sendResult(player, payload.nonce(), "DISABLED", "");
            return;
        }
        if (session.nonces.contains(payload.nonce())) {
            sendResult(player, payload.nonce(), "REPLAYED_REQUEST", "");
            return;
        }
        if (session.lastRequestTick != Long.MIN_VALUE
                && tick - session.lastRequestTick < REQUEST_COOLDOWN_TICKS) {
            sendResult(player, payload.nonce(), "RATE_LIMITED", "");
            return;
        }
        if (session.nonces.size() >= MAX_NONCES) {
            session.nonces.removeFirst();
        }
        session.nonces.add(payload.nonce());
        session.lastRequestTick = tick;

        ServerLevel level = player.level();
        if (!dimensionId(level).equals(payload.dimension().toString())) {
            sendResult(player, payload.nonce(), "OUT_OF_REACH", "");
            return;
        }
        double reach = placementReach(player);
        if (!isFinite(payload.target()) || player.getEyePosition().distanceToSqr(payload.target()) > reach * reach) {
            sendResult(player, payload.nonce(), "OUT_OF_REACH", "");
            return;
        }
        if (!isFinite(payload.velocity()) || payload.velocity().lengthSqr() > MAX_SPEED * MAX_SPEED) {
            sendResult(player, payload.nonce(), "INVALID_NBT", "");
            return;
        }
        if (!Float.isFinite(payload.yaw()) || !Float.isFinite(payload.pitch())) {
            sendResult(player, payload.nonce(), "INVALID_NBT", "");
            return;
        }
        BlockPos targetPos = BlockPos.containing(payload.target());
        if (!level.hasChunkAt(targetPos)) {
            sendResult(player, payload.nonce(), "WORLD_RULE_BLOCKED", "");
            return;
        }
        if (!level.mayInteract(player, targetPos)) {
            sendResult(player, payload.nonce(), "PERMISSION_DENIED", "");
            return;
        }

        CompoundTag requested = payload.entityNbt();
        int[] entityCount = {0};
        if (requested == null || requested.sizeInBytes() > MAX_ENTITY_NBT_BYTES
                || payload.entityType() == null
                || !payload.entityType().toString().equals(readEntityId(requested))
                || !validateEntityTree(requested, 0, entityCount)) {
            sendResult(player, payload.nonce(), "INVALID_NBT", "");
            return;
        }

        List<ItemStack> required = materialsForTree(requested, level, player);
        if (required == null) {
            sendResult(player, payload.nonce(), "UNSUPPORTED_ENTITY", "");
            return;
        }
        boolean creativeMaterialBypass = payload.creativeMaterialBypass() && player.isCreative();
        if (!creativeMaterialBypass && !hasMaterials(player, required)) {
            sendResult(player, payload.nonce(), "NO_MATERIAL", "");
            return;
        }

        Entity root;
        try {
            root = createEntityTree(level, requested, payload.target(), payload.yaw(), payload.pitch(),
                    payload.velocity(), true, 0);
        } catch (RuntimeException ignored) {
            root = null;
        }
        if (root == null) {
            sendResult(player, payload.nonce(), "INVALID_NBT", "");
            return;
        }
        if (!isTreeWithinReach(player, root, reach)) {
            discardTree(root);
            sendResult(player, payload.nonce(), "OUT_OF_REACH", "");
            return;
        }
        if (!isTreePlacementAllowed(level, player, root)) {
            discardTree(root);
            sendResult(player, payload.nonce(), "PERMISSION_DENIED", "");
            return;
        }
        if (!isTreeInsideWorldBorder(level, root) || !canTreeStayAttached(root)) {
            discardTree(root);
            sendResult(player, payload.nonce(), "COLLISION", "");
            return;
        }

        List<ItemStack> snapshot = creativeMaterialBypass
                ? List.of()
                : inventoryItems(player).stream().map(ItemStack::copy).toList();
        if (!creativeMaterialBypass) {
            consumeMaterials(player, required);
        }
        boolean added;
        try {
            added = level.tryAddFreshEntityWithPassengers(root);
        } catch (RuntimeException ignored) {
            added = false;
        }
        if (!added) {
            discardTree(root);
            if (!creativeMaterialBypass) {
                restoreInventory(player, snapshot);
            }
            sendResult(player, payload.nonce(), "INTERNAL_ERROR", "");
            return;
        }
        giveCopperChests(player, requested);
        sendResult(player, payload.nonce(), "SUCCESS", root.getUUID().toString());
    }

    /** 玩家断开连接时清掉会话（token 与 nonce 记录）。 */
    public static void clear(ServerPlayer player) {
        if (player != null) {
            SESSIONS.remove(player.getUUID());
        }
    }

    /** 服务端关闭时清空所有会话。 */
    public static void clearAll() {
        SESSIONS.clear();
    }

    private static void sendResult(ServerPlayer player, long nonce, String status, String uuid) {
        ServerPlayNetworking.send(player, new QuickLitematicaEntityPlacementPayloads.ResultPayload(
                nonce, status, uuid, ""));
    }

    private static double placementReach(ServerPlayer player) {
        double reach = player == null ? DEFAULT_REACH : player.entityInteractionRange();
        return Math.max(0.0D, Math.min(MAX_REACH, reach));
    }

    private static String readEntityId(CompoundTag nbt) {
        String raw = stringValue(nbt, "id");
        Identifier parsed = Identifier.tryParse(raw);
        return parsed == null ? null : parsed.toString();
    }

    private static boolean validateEntityTree(CompoundTag nbt, int depth, int[] entityCount) {
        if (depth > MAX_ENTITY_TREE_DEPTH || ++entityCount[0] > MAX_ENTITY_TREE_SIZE) {
            return false;
        }
        String id = readEntityId(nbt);
        if (id == null || entityTypeForId(id) == null) {
            return false;
        }
        if (!isFinite(readVector(nbt, "Motion")) || readVector(nbt, "Motion").lengthSqr() > MAX_SPEED * MAX_SPEED) {
            return false;
        }
        if (!isFiniteRotation(nbt)) {
            return false;
        }
        if (nbt.contains("Passengers") && !isTagOfType(nbt, "Passengers", Tag.TAG_LIST)) {
            return false;
        }
        ListTag passengers = listValue(nbt, "Passengers");
        if (!isListOf(passengers, Tag.TAG_COMPOUND)) {
            return false;
        }
        for (int i = 0; i < passengers.size(); i++) {
            if (!validateEntityTree(compoundAt(passengers, i), depth + 1, entityCount)) {
                return false;
            }
        }
        return true;
    }

    private static Entity createEntityTree(
            ServerLevel level,
            CompoundTag nbt,
            Vec3 rootPosition,
            float rootYaw,
            float rootPitch,
            Vec3 rootVelocity,
            boolean root,
            int depth
    ) {
        if (depth > MAX_ENTITY_TREE_DEPTH) {
            return null;
        }
        String id = readEntityId(nbt);
        EntityType<?> type = id == null ? null : entityTypeForId(id);
        if (type == null) {
            return null;
        }
        Entity entity = createEntity(type, level);
        if (entity == null) {
            return null;
        }
        boolean blockAttached = entity instanceof BlockAttachedEntity;
        CompoundTag clean = sanitizeSingleEntity(nbt, id);
        if (blockAttached) {
            // BlockAttachedEntity validates TileX/Y/Z against Pos during load before keeping its attachment point.
            ListTag position = new ListTag();
            position.add(DoubleTag.valueOf(rootPosition.x));
            position.add(DoubleTag.valueOf(rootPosition.y));
            position.add(DoubleTag.valueOf(rootPosition.z));
            clean.put("Pos", position);
        }
        loadEntity(entity, clean, level);
        float yaw = root ? rootYaw : readRotation(nbt, 0);
        float pitch = root ? rootPitch : readRotation(nbt, 1);
        Vec3 velocity = root ? rootVelocity : readVector(nbt, "Motion");
        if (!blockAttached) {
            entity.snapTo(rootPosition.x, rootPosition.y, rootPosition.z, yaw, pitch);
        }
        entity.setDeltaMovement(velocity);

        ListTag passengers = listValue(nbt, "Passengers");
        for (int i = 0; i < passengers.size(); i++) {
            Entity passenger = createEntityTree(level, compoundAt(passengers, i), rootPosition,
                    rootYaw, rootPitch, rootVelocity, false, depth + 1);
            if (passenger == null || !startRiding(passenger, entity)) {
                return null;
            }
        }
        return entity;
    }

    private static CompoundTag sanitizeSingleEntity(CompoundTag source, String id) {
        CompoundTag clean = source.copy();
        for (String key : List.of(
                "UUID", "UUIDMost", "UUIDLeast", "Pos", "Motion", "Rotation", "Passengers", "Dimension",
                "Leash", "leash", "Owner", "OwnerUUID", "Thrower", "Attributes", "attributes",
                "ActiveEffects", "active_effects", "Invulnerable", "NoAI", "Command", "LastOutput",
                "SuccessCount", "DeathLootTable", "DeathLootTableSeed", "Offers", "Gossips",
                // 容器载具的战利品表：不清掉就等于给玩家刷任意战利品表
                "LootTable", "LootTableSeed"
        )) {
            clean.remove(key);
        }
        String path = pathOf(id);
        if (path.equals("item")) {
            clean.remove("Age");
            clean.remove("PickupDelay");
        }
        if (path.equals("furnace_minecart")) {
            clean.remove("Fuel");
            clean.remove("PushX");
            clean.remove("PushZ");
        }
        if (path.equals("tnt_minecart") || path.equals("creeper")) {
            // 1.21.11 起是 snake_case 小写键（fuse / explosion_power / explosion_speed_factor / explosion_radius）
            clean.remove("Fuse");
            clean.remove("ExplosionRadius");
            clean.remove("explosion_radius");
            clean.remove("fuse");
            clean.remove("explosion_power");
            clean.remove("explosion_speed_factor");
            clean.remove("ignited");
            clean.remove("powered");
        }
        return clean;
    }

    private static boolean isTreeInsideWorldBorder(ServerLevel level, Entity root) {
        if (!level.getWorldBorder().isWithinBounds(root.getBoundingBox())) {
            return false;
        }
        for (Entity passenger : root.getPassengers()) {
            if (!isTreeInsideWorldBorder(level, passenger)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isTreeWithinReach(ServerPlayer player, Entity root, double reach) {
        if (player.getEyePosition().distanceToSqr(root.position()) > reach * reach) {
            return false;
        }
        for (Entity passenger : root.getPassengers()) {
            if (!isTreeWithinReach(player, passenger, reach)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isTreePlacementAllowed(ServerLevel level, ServerPlayer player, Entity root) {
        BlockPos position = root instanceof BlockAttachedEntity attached ? attached.getPos() : root.blockPosition();
        if (!level.hasChunkAt(position) || !level.mayInteract(player, position)) {
            return false;
        }
        for (Entity passenger : root.getPassengers()) {
            if (!isTreePlacementAllowed(level, player, passenger)) {
                return false;
            }
        }
        return true;
    }

    private static boolean canTreeStayAttached(Entity root) {
        if (root instanceof BlockAttachedEntity attached && !attached.survives()) {
            return false;
        }
        for (Entity passenger : root.getPassengers()) {
            if (!canTreeStayAttached(passenger)) {
                return false;
            }
        }
        return true;
    }

    private static void discardTree(Entity root) {
        root.getPassengersAndSelf().toList().forEach(Entity::discard);
    }

    private static List<ItemStack> materialsForTree(
            CompoundTag root,
            ServerLevel level,
            ServerPlayer player
    ) {
        List<ItemStack> materials = new ArrayList<>();
        int[] count = {0};
        return appendEntityTreeMaterials(root, level, materials, 0, count, player)
                ? mergeMaterials(materials)
                : null;
    }

    private static boolean appendEntityTreeMaterials(
            CompoundTag nbt,
            ServerLevel level,
            List<ItemStack> materials,
            int depth,
            int[] count,
            ServerPlayer player
    ) {
        if (depth > MAX_ENTITY_TREE_DEPTH || ++count[0] > MAX_ENTITY_TREE_SIZE) {
            return false;
        }
        String id = readEntityId(nbt);
        if (id == null || entityTypeForId(id) == null) {
            return false;
        }
        if (!appendConstructedEntityMaterials(id, materials, player)) {
            ItemStack baseStack = stackForEntity(id, nbt, level);
            if (baseStack == null || baseStack.isEmpty()) {
                return false;
            }
            materials.add(baseStack);
        }

        if (!pathOf(id).equals("item") && !appendStoredItem(materials, nbt, "Item", level)) {
            return false;
        }
        for (String key : List.of("SaddleItem", "ArmorItem", "DecorItem", "body_armor_item")) {
            if (!appendStoredItem(materials, nbt, key, level)) {
                return false;
            }
        }
        if (isChestedHorse(id, nbt)) {
            materials.add(new ItemStack(Items.CHEST));
        }
        for (String key : List.of("Inventory", "ArmorItems", "HandItems")) {
            if (!appendStoredItems(materials, nbt, key, level, 0)) {
                return false;
            }
        }
        // 1.21.11 生物装备存在顶层 "equipment" 复合标签里（mainhand/offhand/head/chest/legs/feet/body/saddle）：
        // 每件装备都要算进材料，否则等于白送装备
        if (!appendEquipment(materials, nbt, level)) {
            return false;
        }
        int containerCapacity = containerCapacity(id, nbt);
        if (containerCapacity == Integer.MIN_VALUE
                || !appendStoredItems(materials, nbt, "Items", level, containerCapacity)) {
            return false;
        }

        ListTag passengers = listValue(nbt, "Passengers");
        for (int i = 0; i < passengers.size(); i++) {
            if (!appendEntityTreeMaterials(compoundAt(passengers, i), level, materials, depth + 1, count, player)) {
                return false;
            }
        }
        return true;
    }

    private static boolean appendEquipment(List<ItemStack> materials, CompoundTag nbt, ServerLevel level) {
        if (!nbt.contains("equipment")) {
            return true;
        }
        if (!isTagOfType(nbt, "equipment", Tag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag equipment = compoundValue(nbt, "equipment");
        for (String slot : equipment.keySet()) {
            Tag value = equipment.get(slot);
            if (value == null) {
                continue;
            }
            if (!(value instanceof CompoundTag itemTag)) {
                return false;
            }
            if (itemTag.isEmpty()) {
                continue;
            }
            ItemStack stack = parseItem(level, itemTag);
            if (stack.isEmpty()) {
                return false;
            }
            materials.add(stack);
        }
        return true;
    }

    private static ItemStack stackForEntity(String id, CompoundTag nbt, ServerLevel level) {
        if (id == null) {
            return null;
        }
        if (pathOf(id).equals("item")) {
            if (!isTagOfType(nbt, "Item", Tag.TAG_COMPOUND)) {
                return null;
            }
            ItemStack stack = parseItem(level, compoundValue(nbt, "Item"));
            return stack.isEmpty() ? null : stack;
        }
        String path = pathOf(id);
        Item direct = switch (path) {
            case "armor_stand" -> Items.ARMOR_STAND;
            case "painting" -> Items.PAINTING;
            case "item_frame" -> Items.ITEM_FRAME;
            case "glow_item_frame" -> Items.GLOW_ITEM_FRAME;
            case "end_crystal" -> Items.END_CRYSTAL;
            case "minecart" -> Items.MINECART;
            case "chest_minecart" -> Items.CHEST_MINECART;
            case "furnace_minecart" -> Items.FURNACE_MINECART;
            case "tnt_minecart" -> Items.TNT_MINECART;
            case "hopper_minecart" -> Items.HOPPER_MINECART;
            case "boat" -> boatItem(stringValue(nbt, "Type"), false);
            case "chest_boat" -> boatItem(stringValue(nbt, "Type"), true);
            default -> null;
        };
        if (direct == null && isSplitBoatPath(path)) {
            direct = itemForId(namespaceOf(id), path);
        }
        if (direct != null) {
            return new ItemStack(direct);
        }
        Item egg = itemForId(namespaceOf(id), path + "_spawn_egg");
        return egg == null ? null : new ItemStack(egg);
    }

    private static boolean appendConstructedEntityMaterials(
            String id,
            List<ItemStack> materials,
            ServerPlayer player
    ) {
        String path = pathOf(id);
        Item spawnEgg = itemForId(namespaceOf(id), path + "_spawn_egg");
        if (spawnEgg != null && hasInventoryItem(player, spawnEgg)) {
            return false;
        }
        switch (path) {
            case "snow_golem" -> {
                materials.add(new ItemStack(constructionPumpkin(player)));
                materials.add(new ItemStack(Items.SNOW_BLOCK, 2));
                return true;
            }
            case "iron_golem" -> {
                materials.add(new ItemStack(constructionPumpkin(player)));
                materials.add(new ItemStack(Items.IRON_BLOCK, 4));
                return true;
            }
            case "copper_golem" -> {
                Item copperBlock = itemForId("minecraft", "copper_block");
                if (copperBlock == null) {
                    return false;
                }
                materials.add(new ItemStack(copperBlock));
                materials.add(new ItemStack(constructionPumpkin(player)));
                return true;
            }
            case "wither" -> {
                materials.add(new ItemStack(constructionWitherBase(player), 4));
                materials.add(new ItemStack(Items.WITHER_SKELETON_SKULL, 3));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static boolean hasInventoryItem(ServerPlayer player, Item item) {
        return player != null && inventoryItems(player).stream()
                .anyMatch(stack -> stack.is(item) && !stack.isEmpty());
    }

    private static Item constructionPumpkin(ServerPlayer player) {
        return hasInventoryItem(player, Items.CARVED_PUMPKIN)
                ? Items.CARVED_PUMPKIN
                : hasInventoryItem(player, Items.PUMPKIN)
                ? Items.PUMPKIN
                : Items.CARVED_PUMPKIN;
    }

    private static Item constructionWitherBase(ServerPlayer player) {
        return hasInventoryItem(player, Items.SOUL_SAND)
                ? Items.SOUL_SAND
                : hasInventoryItem(player, Items.SOUL_SOIL)
                ? Items.SOUL_SOIL
                : Items.SOUL_SAND;
    }

    private static void giveCopperChests(ServerPlayer player, CompoundTag root) {
        Item copperChest = itemForId("minecraft", "copper_chest");
        if (copperChest == null) {
            return;
        }
        int count = countEntities(root, "copper_golem");
        for (int index = 0; index < count; index++) {
            ItemStack stack = new ItemStack(copperChest);
            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                player.drop(stack, false);
            }
        }
    }

    private static int countEntities(CompoundTag nbt, String path) {
        String id = readEntityId(nbt);
        int count = path.equals(id == null ? "" : pathOf(id)) ? 1 : 0;
        ListTag passengers = listValue(nbt, "Passengers");
        for (int index = 0; index < passengers.size(); index++) {
            count += countEntities(compoundAt(passengers, index), path);
        }
        return count;
    }

    private static boolean appendStoredItem(
            List<ItemStack> materials,
            CompoundTag nbt,
            String key,
            ServerLevel level
    ) {
        if (!nbt.contains(key)) {
            return true;
        }
        if (!isTagOfType(nbt, key, Tag.TAG_COMPOUND)) {
            return false;
        }
        CompoundTag itemNbt = compoundValue(nbt, key);
        if (itemNbt.isEmpty()) {
            return true;
        }
        ItemStack stack = parseItem(level, itemNbt);
        if (stack.isEmpty()) {
            return false;
        }
        materials.add(stack);
        return true;
    }

    private static boolean appendStoredItems(
            List<ItemStack> materials,
            CompoundTag nbt,
            String key,
            ServerLevel level,
            int capacity
    ) {
        if (!nbt.contains(key)) {
            return true;
        }
        if (!isTagOfType(nbt, key, Tag.TAG_LIST)) {
            return false;
        }
        ListTag items = listValue(nbt, key);
        if (!isListOf(items, Tag.TAG_COMPOUND)) {
            return false;
        }
        if (capacity < 0 && !items.isEmpty()) {
            return false;
        }
        Set<Integer> slots = capacity > 0 ? new HashSet<>() : null;
        for (int i = 0; i < items.size(); i++) {
            CompoundTag itemNbt = compoundAt(items, i);
            if (itemNbt.isEmpty()) {
                continue;
            }
            if (capacity > 0) {
                int slot = byteValue(itemNbt, "Slot") & 255;
                if (!isTagOfType(itemNbt, "Slot", Tag.TAG_BYTE) || slot >= capacity || !slots.add(slot)) {
                    return false;
                }
            }
            ItemStack stack = parseItem(level, itemNbt);
            if (stack.isEmpty()) {
                return false;
            }
            materials.add(stack);
        }
        return true;
    }

    private static Item boatItem(String type, boolean chest) {
        String prefix = switch (type) {
            case "spruce", "birch", "jungle", "acacia", "cherry", "dark_oak", "mangrove", "bamboo", "oak", "" ->
                    type.isEmpty() ? "oak" : type;
            default -> null;
        };
        if (prefix == null) {
            return null;
        }
        String path = prefix.equals("bamboo")
                ? (chest ? "bamboo_chest_raft" : "bamboo_raft")
                : (prefix + (chest ? "_chest_boat" : "_boat"));
        return itemForId("minecraft", path);
    }

    private static boolean isChestedHorse(String id, CompoundTag nbt) {
        return switch (pathOf(id)) {
            case "donkey", "mule", "llama", "trader_llama" -> booleanValue(nbt, "ChestedHorse");
            default -> false;
        };
    }

    private static int containerCapacity(String id, CompoundTag nbt) {
        String path = pathOf(id);
        if (path.endsWith("_chest_boat") || path.endsWith("_chest_raft")) {
            return 27;
        }
        return switch (path) {
            case "hopper_minecart" -> 5;
            case "chest_minecart", "chest_boat" -> 27;
            case "donkey", "mule" -> booleanValue(nbt, "ChestedHorse") ? 15 : -1;
            case "llama", "trader_llama" -> llamaContainerCapacity(nbt);
            default -> -1;
        };
    }

    private static int llamaContainerCapacity(CompoundTag nbt) {
        if (!booleanValue(nbt, "ChestedHorse")) {
            return -1;
        }
        int strength = intValue(nbt, "Strength");
        return strength >= 1 && strength <= 5 ? strength * 3 : Integer.MIN_VALUE;
    }

    private static boolean hasMaterials(ServerPlayer player, List<ItemStack> required) {
        for (ItemStack wanted : required) {
            int count = 0;
            for (ItemStack actual : inventoryItems(player)) {
                if (ItemStack.isSameItemSameComponents(actual, wanted)) {
                    count += actual.getCount();
                }
            }
            if (count < wanted.getCount()) {
                return false;
            }
        }
        return true;
    }

    private static List<ItemStack> mergeMaterials(List<ItemStack> materials) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack material : materials) {
            if (material.isEmpty()) {
                continue;
            }
            ItemStack existing = merged.stream()
                    .filter(stack -> ItemStack.isSameItemSameComponents(stack, material))
                    .findFirst()
                    .orElse(null);
            if (existing == null) {
                merged.add(material.copy());
            } else {
                existing.grow(material.getCount());
            }
        }
        return merged;
    }

    private static void consumeMaterials(ServerPlayer player, List<ItemStack> required) {
        for (ItemStack wanted : required) {
            int left = wanted.getCount();
            for (ItemStack actual : inventoryItems(player)) {
                if (left <= 0) {
                    break;
                }
                if (!ItemStack.isSameItemSameComponents(actual, wanted)) {
                    continue;
                }
                int amount = Math.min(left, actual.getCount());
                actual.shrink(amount);
                left -= amount;
            }
        }
        player.getInventory().setChanged();
    }

    private static void restoreInventory(ServerPlayer player, List<ItemStack> snapshot) {
        for (int i = 0; i < snapshot.size() && i < inventoryItems(player).size(); i++) {
            player.getInventory().setItem(i, snapshot.get(i).copy());
        }
        player.getInventory().setChanged();
    }

    private static Vec3 readVector(CompoundTag nbt, String key) {
        if (!nbt.contains(key)) {
            return Vec3.ZERO;
        }
        if (!isTagOfType(nbt, key, Tag.TAG_LIST)) {
            return new Vec3(Double.NaN, Double.NaN, Double.NaN);
        }
        ListTag list = listValue(nbt, key);
        if (list.size() != 3 || !isListOf(list, Tag.TAG_DOUBLE)) {
            return new Vec3(Double.NaN, Double.NaN, Double.NaN);
        }
        return new Vec3(doubleAt(list, 0), doubleAt(list, 1), doubleAt(list, 2));
    }

    private static float readRotation(CompoundTag nbt, int index) {
        if (!nbt.contains("Rotation")) {
            return 0.0F;
        }
        ListTag rotation = listValue(nbt, "Rotation");
        return rotation.size() > index ? floatAt(rotation, index) : 0.0F;
    }

    private static boolean isFiniteRotation(CompoundTag nbt) {
        if (!nbt.contains("Rotation")) {
            return true;
        }
        if (!isTagOfType(nbt, "Rotation", Tag.TAG_LIST)) {
            return false;
        }
        ListTag rotation = listValue(nbt, "Rotation");
        return rotation.size() == 2 && isListOf(rotation, Tag.TAG_FLOAT)
                && Float.isFinite(floatAt(rotation, 0)) && Float.isFinite(floatAt(rotation, 1));
    }

    private static boolean isFinite(Vec3 value) {
        return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
    }

    private static String dimensionId(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    private static EntityType<?> entityTypeForId(String value) {
        Identifier id = Identifier.tryParse(value);
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            return null;
        }
        return BuiltInRegistries.ENTITY_TYPE.getValue(id);
    }

    private static Item itemForId(String namespace, String path) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return null;
        }
        return BuiltInRegistries.ITEM.getValue(id);
    }

    private static Entity createEntity(EntityType<?> type, ServerLevel level) {
        return type.create(level, EntitySpawnReason.LOAD);
    }

    private static void loadEntity(Entity entity, CompoundTag nbt, ServerLevel level) {
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), nbt));
    }

    private static boolean startRiding(Entity passenger, Entity vehicle) {
        return passenger.startRiding(vehicle, true, true);
    }

    private static NonNullList<ItemStack> inventoryItems(ServerPlayer player) {
        return player.getInventory().getNonEquipmentItems();
    }

    private static ItemStack parseItem(ServerLevel level, CompoundTag nbt) {
        return ItemStack.OPTIONAL_CODEC
                .parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), nbt)
                .result().orElse(ItemStack.EMPTY);
    }

    private static boolean isTagOfType(CompoundTag nbt, String key, int type) {
        Tag value = nbt.get(key);
        return value != null && value.getId() == type;
    }

    private static ListTag listValue(CompoundTag nbt, String key) {
        Tag value = nbt.get(key);
        return value instanceof ListTag list ? list : new ListTag();
    }

    private static CompoundTag compoundValue(CompoundTag nbt, String key) {
        Tag value = nbt.get(key);
        return value instanceof CompoundTag compound ? compound : new CompoundTag();
    }

    private static CompoundTag compoundAt(ListTag list, int index) {
        return list.getCompoundOrEmpty(index);
    }

    private static String stringValue(CompoundTag nbt, String key) {
        return nbt.getStringOr(key, "");
    }

    private static boolean booleanValue(CompoundTag nbt, String key) {
        return nbt.getBooleanOr(key, false);
    }

    private static int intValue(CompoundTag nbt, String key) {
        return nbt.getIntOr(key, 0);
    }

    private static byte byteValue(CompoundTag nbt, String key) {
        return nbt.getByteOr(key, (byte) 0);
    }

    private static double doubleAt(ListTag list, int index) {
        return list.getDouble(index).orElse(Double.NaN);
    }

    private static float floatAt(ListTag list, int index) {
        return list.getFloat(index).orElse(Float.NaN);
    }

    private static boolean isListOf(ListTag list, int type) {
        for (Tag element : list) {
            if (element.getId() != type) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSplitBoatPath(String path) {
        return path.endsWith("_boat") || path.endsWith("_chest_boat")
                || path.endsWith("_raft") || path.endsWith("_chest_raft");
    }

    private static String namespaceOf(String id) {
        int separator = id.indexOf(':');
        return separator < 0 ? "minecraft" : id.substring(0, separator);
    }

    private static String pathOf(String id) {
        int separator = id.indexOf(':');
        return separator < 0 ? id : id.substring(separator + 1);
    }

    private static final class Session {
        private final String token;
        private final boolean enabled;
        private final Deque<Long> nonces = new ArrayDeque<>();
        private long lastRequestTick = Long.MIN_VALUE;

        private Session(String token, boolean enabled) {
            this.token = token;
            this.enabled = enabled;
        }
    }
}
