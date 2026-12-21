package com.example.carpetaddon.quickcraft;

import com.example.carpetaddon.CarpetAddonSettings;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 服务端自动合成端点（规则 {@code quickCraftAutoCraft} + {@code quickCraftAutoCraftWhitelist}）。
 *
 * <p>客户端只说"我要合成某个物品、做几次"，服务端用原版配方表重新计算材料、从背包扣除、
 * 把产物发回背包。只接受白名单里的物品，且只支持原版形状/无序工作台配方
 * （{@link ShapedRecipe} / {@link ShapelessRecipe}），带容器返还物的配方直接拒绝，避免物品丢失。
 *
 * <p>本协议是 DFT 自有通道（{@code carpet-addon:craft_*}），必须由装有本附属并开启规则的服务端提供。
 */
public final class QuickCraftAutoCraftServer {
    private static final int MAX_NONCES = 64;
    private static final Map<UUID, Session> SESSIONS = new java.util.concurrent.ConcurrentHashMap<>();

    private QuickCraftAutoCraftServer() {
    }

    public static void handleHello(ServerPlayer player, QuickCraftAutoCraftPayloads.HelloPayload payload) {
        if (player == null) {
            return;
        }
        boolean compatible = payload.version() == QuickCraftAutoCraftPayloads.PROTOCOL_VERSION;
        String token = UUID.randomUUID().toString();
        Session session = new Session(token, compatible && CarpetAddonSettings.quickCraftAutoCraft);
        // 重发 hello 不能清掉冷却/重放记录，否则客户端可以靠 hello 刷掉 2 刻冷却与 nonce 记忆
        Session previous = SESSIONS.get(player.getUUID());
        if (previous != null) {
            session.nonces.addAll(previous.nonces);
            session.lastRequestTick = previous.lastRequestTick;
        }
        SESSIONS.put(player.getUUID(), session);
        ServerPlayNetworking.send(player, new QuickCraftAutoCraftPayloads.CapabilityPayload(
                QuickCraftAutoCraftPayloads.PROTOCOL_VERSION,
                session.enabled,
                QuickCraftAutoCraftPayloads.MAX_CRAFTS_PER_REQUEST,
                QuickCraftAutoCraftPayloads.REQUEST_COOLDOWN_TICKS,
                token
        ));
    }

    public static void handleRequest(ServerPlayer player, QuickCraftAutoCraftPayloads.RequestPayload payload) {
        if (player == null || payload == null) {
            return;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || !session.token.equals(payload.sessionToken())) {
            sendResult(player, payload.nonce(), "DISABLED", 0);
            return;
        }
        long tick = player.level().getGameTime();
        if (!session.enabled || !CarpetAddonSettings.quickCraftAutoCraft) {
            sendResult(player, payload.nonce(), "DISABLED", 0);
            return;
        }
        if (session.nonces.contains(payload.nonce())) {
            sendResult(player, payload.nonce(), "REPLAYED_REQUEST", 0);
            return;
        }
        if (session.lastRequestTick != Long.MIN_VALUE
                && tick - session.lastRequestTick < QuickCraftAutoCraftPayloads.REQUEST_COOLDOWN_TICKS) {
            // 被限速的请求不消耗 nonce 窗口
            sendResult(player, payload.nonce(), "RATE_LIMITED", 0);
            return;
        }
        if (session.nonces.size() >= MAX_NONCES) {
            session.nonces.removeFirst();
        }
        session.nonces.add(payload.nonce());
        session.lastRequestTick = tick;

        Identifier itemId = payload.itemId();
        if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
            sendResult(player, payload.nonce(), "INVALID", 0);
            return;
        }
        Item wanted = BuiltInRegistries.ITEM.getValue(itemId);
        int requested = payload.count();
        if (requested <= 0) {
            sendResult(player, payload.nonce(), "INVALID", 0);
            return;
        }
        int crafts = Math.min(requested, QuickCraftAutoCraftPayloads.MAX_CRAFTS_PER_REQUEST);
        if (!whitelisted(wanted)) {
            sendResult(player, payload.nonce(), "NOT_ALLOWED", 0);
            return;
        }

        CraftOutcome outcome = craft(player, wanted, crafts);
        if (!outcome.missingItems().isEmpty()) {
            ServerPlayNetworking.send(player, new QuickCraftAutoCraftPayloads.MissingPayload(
                    payload.nonce(), outcome.missingItems()));
        }
        sendResult(player, payload.nonce(), outcome.status(), outcome.crafted());
    }

    public static void clear(ServerPlayer player) {
        if (player != null) {
            SESSIONS.remove(player.getUUID());
        }
    }

    public static void clearAll() {
        SESSIONS.clear();
    }

    private static void sendResult(ServerPlayer player, long nonce, String status, int crafted) {
        ServerPlayNetworking.send(player, new QuickCraftAutoCraftPayloads.ResultPayload(nonce, status, crafted, ""));
    }

    // ---------------------------------------------------------------- whitelist

    static boolean whitelisted(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        if (id == null) {
            return false;
        }
        String path = id.getPath();
        for (String token : parseTokens(CarpetAddonSettings.quickCraftAutoCraftWhitelist)) {
            String t = token.toLowerCase(Locale.ROOT);
            if (t.equals("*")) {
                return true;
            }
            if (t.contains(":")) {
                if (id.toString().equals(t)) {
                    return true;
                }
            } else if (path.equals(t) || path.endsWith("_" + t)) {
                // 只做整名或下划线后缀匹配，避免 "raft" 命中文 "crafting_table" 之类的子串误伤
                return true;
            }
        }
        return false;
    }

    static List<String> parseTokens(String value) {
        String raw = value == null ? "" : value.trim();
        if (raw.isEmpty() || raw.equalsIgnoreCase("false")) {
            return List.of();
        }
        if (raw.startsWith("[") && raw.endsWith("]")) {
            raw = raw.substring(1, raw.length() - 1);
        }
        List<String> tokens = new ArrayList<>();
        for (String part : raw.split(",")) {
            String token = part.trim();
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    // ---------------------------------------------------------------- crafting

    private record Candidate(List<Ingredient> ingredients, ItemStack result) {
    }

    private record CraftOutcome(String status, int crafted, List<Identifier> missingItems) {
    }

    private static CraftOutcome craft(ServerPlayer player, Item wanted, int maxCrafts) {
        MinecraftServer server = player.level().getServer();
        HolderLookup.Provider registries = player.level().registryAccess();
        List<Candidate> candidates = candidatesFor(server, registries, wanted);
        if (candidates.isEmpty()) {
            return new CraftOutcome("NO_RECIPE", 0, List.of());
        }

        NonNullList<ItemStack> inventory = player.getInventory().getNonEquipmentItems();
        List<ItemStack> base = new ArrayList<>(inventory.size());
        for (ItemStack stack : inventory) {
            base.add(stack.copy());
        }

        for (Candidate candidate : candidates) {
            List<ItemStack> sim = copyOf(base);
            int possible = 0;
            while (possible < maxCrafts) {
                // 每次尝试都在副本上做，成功了才替换 sim：失败的半截消耗不能写进背包
                List<ItemStack> attempt = copyOf(sim);
                if (!consumeOnce(attempt, candidate.ingredients())) {
                    break;
                }
                sim = attempt;
                possible++;
            }
            if (possible <= 0) {
                continue;
            }
            for (int i = 0; i < inventory.size() && i < sim.size(); i++) {
                player.getInventory().setItem(i, sim.get(i));
            }
            player.getInventory().setChanged();
            for (int i = 0; i < possible; i++) {
                ItemStack output = candidate.result().copy();
                if (!player.getInventory().add(output) && !output.isEmpty()) {
                    player.drop(output, false);
                }
            }
            player.inventoryMenu.broadcastChanges();
            return new CraftOutcome("SUCCESS", possible, List.of());
        }
        List<Identifier> missing = List.of();
        for (Candidate candidate : candidates) {
            List<Identifier> candidateMissing = missingIngredients(base, candidate.ingredients());
            if (!candidateMissing.isEmpty() && (missing.isEmpty() || candidateMissing.size() < missing.size())) {
                missing = candidateMissing;
            }
        }
        return new CraftOutcome("NO_MATERIAL", 0, missing);
    }

    /**
     * 计算某个配方在原背包里缺哪些原料：逐个 ingredient 匹配，匹配不到时把它所有等价物品 ID 收进结果
     * （客户端拿这些 ID 去潜影盒里找）。一旦遇到带容器返还物的原料直接返回空列表，不去引导客户端取料。
     */
    private static List<Identifier> missingIngredients(List<ItemStack> base, List<Ingredient> ingredients) {
        List<Identifier> missing = new ArrayList<>();
        List<ItemStack> sim = copyOf(base);
        for (Ingredient ingredient : ingredients) {
            int pick = pickForIngredient(sim, ingredient);
            if (pick >= 0) {
                sim.get(pick).shrink(1);
                continue;
            }
            for (Holder<Item> holder : ingredient.items().limit(6).toList()) {
                Identifier id = BuiltInRegistries.ITEM.getKey(holder.value());
                if (id != null && !missing.contains(id)
                        && missing.size() < QuickCraftAutoCraftPayloads.MissingPayload.MAX_ITEMS) {
                    missing.add(id);
                }
            }
        }
        return missing;
    }

    private static List<ItemStack> copyOf(List<ItemStack> source) {
        List<ItemStack> copy = new ArrayList<>(source.size());
        for (ItemStack stack : source) {
            copy.add(stack.copy());
        }
        return copy;
    }

    private static List<Candidate> candidatesFor(
            MinecraftServer server,
            HolderLookup.Provider registries,
            Item wanted
    ) {
        List<Candidate> candidates = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            if (!(recipe instanceof ShapedRecipe) && !(recipe instanceof ShapelessRecipe)) {
                continue;
            }
            if (!(recipe instanceof CraftingRecipe crafting) || recipe.isSpecial()) {
                continue;
            }
            PlacementInfo info = recipe.placementInfo();
            if (info.isImpossibleToPlace()) {
                continue;
            }
            List<Ingredient> ingredients = info.ingredients();
            if (ingredients.isEmpty()) {
                continue;
            }
            ItemStack result;
            try {
                result = crafting.assemble(inputFor(ingredients), registries);
            } catch (RuntimeException ignored) {
                continue;
            }
            if (result.isEmpty() || !result.is(wanted)) {
                continue;
            }
            candidates.add(new Candidate(ingredients, result));
        }
        return candidates;
    }

    private static CraftingInput inputFor(List<Ingredient> ingredients) {
        List<ItemStack> cells = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            if (i < ingredients.size()) {
                Ingredient ingredient = ingredients.get(i);
                Holder<Item> holder = ingredient.items().findFirst().orElse(null);
                cells.add(holder == null ? ItemStack.EMPTY : new ItemStack(holder.value()));
            } else {
                cells.add(ItemStack.EMPTY);
            }
        }
        return CraftingInput.of(3, 3, cells);
    }

    private static boolean consumeOnce(List<ItemStack> sim, List<Ingredient> ingredients) {
        for (Ingredient ingredient : ingredients) {
            int pick = pickForIngredient(sim, ingredient);
            if (pick < 0) {
                return false;
            }
            ItemStack stack = sim.get(pick);
            stack.shrink(1);
        }
        return true;
    }

    /**
     * 找一个可以安全消耗的匹配物品：优先不带容器返还物的（不处理奶桶之类的返还，不让这类配方参与自动合成），
     * 找不到就返回 -1。这样同一个配方里如果既有带返还物又有不带返还物的同类物品，会选不带返还物的那个。
     */
    private static int pickForIngredient(List<ItemStack> sim, Ingredient ingredient) {
        for (int i = 0; i < sim.size(); i++) {
            ItemStack stack = sim.get(i);
            if (!stack.isEmpty() && stack.getCount() > 0 && ingredient.test(stack)
                    && stack.getItem().getCraftingRemainder().isEmpty()) {
                return i;
            }
        }
        return -1;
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
