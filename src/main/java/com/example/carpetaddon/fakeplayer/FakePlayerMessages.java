package com.example.carpetaddon.fakeplayer;

import com.example.carpetaddon.CarpetAddon;
import com.example.carpetaddon.CarpetAddonSettings;
import com.example.carpetaddon.CarpetAddonSettings.FakePlayerMessageMode;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Carpet 假人（{@code carpet.patches.EntityPlayerMPFake}）加入/退出消息的
 * “假的 / 由 xxx 召唤”标记逻辑。
 *
 * <p>召唤者记录会保存到世界目录的 {@code carpetaddon-summoners.json}，
 * 服务器重启后仍能识别。</p>
 */
public final class FakePlayerMessages {
    private FakePlayerMessages() {
    }

    /** 召唤者；{@code name == null} 表示服务器/控制台来源 */
    private record Summoner(String name) {
        private static final Summoner SERVER = new Summoner(null);
    }

    private static final String SERVER_MARK = "";
    private static final String FILE_NAME = "carpetaddon-summoners.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    /** key = 假人名字（小写） */
    private static final Map<String, Summoner> SUMMONERS = new ConcurrentHashMap<>();
    private static final ThreadLocal<ServerPlayer> JOINING = new ThreadLocal<>();
    private static final ThreadLocal<Deque<CommandSourceStack>> COMMAND_SOURCES =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static volatile Path summonerFile;

    // --- 服务器/世界生命周期 ---

    /** 由 CarpetExtension.onServerLoaded 调用：载入当前世界的召唤者记录 */
    public static void attachServer(MinecraftServer server) {
        summonerFile = server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME);
        load();
    }

    public static void clear() {
        SUMMONERS.clear();
        JOINING.remove();
        COMMAND_SOURCES.remove();
        summonerFile = null;
    }

    private static void load() {
        SUMMONERS.clear();
        Path file = summonerFile;
        if (file == null || !Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Map<String, String> stored = GSON.fromJson(reader, MAP_TYPE);
            if (stored != null) {
                stored.forEach((name, value) -> SUMMONERS.put(key(name), toSummoner(value)));
            }
        } catch (Exception e) {
            CarpetAddon.LOGGER.warn("Failed to load fake player summoners from {}", file, e);
        }
    }

    private static void save() {
        Path file = summonerFile;
        if (file == null) {
            return;
        }
        try {
            Map<String, String> stored = new HashMap<>();
            SUMMONERS.forEach((name, summoner) ->
                    stored.put(name, summoner.name() == null ? SERVER_MARK : summoner.name()));
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(stored, MAP_TYPE, writer);
            }
        } catch (Exception e) {
            CarpetAddon.LOGGER.warn("Failed to save fake player summoners to {}", file, e);
        }
    }

    private static Summoner toSummoner(String value) {
        return SERVER_MARK.equals(value) ? Summoner.SERVER : new Summoner(value);
    }

    // --- 命令来源（CommandsCommandContextMixin 调用） ---

    public static void pushCommandSource(CommandSourceStack source) {
        COMMAND_SOURCES.get().push(source);
    }

    public static void popCommandSource() {
        Deque<CommandSourceStack> stack = COMMAND_SOURCES.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            COMMAND_SOURCES.remove();
        }
    }

    public static CommandSourceStack currentCommandSource() {
        Deque<CommandSourceStack> stack = COMMAND_SOURCES.get();
        return stack.isEmpty() ? null : stack.peek();
    }

    // --- 召唤者记录 ---

    public static void recordSummoner(String fakePlayerName, CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        Summoner summoner = player != null ? new Summoner(player.getScoreboardName()) : Summoner.SERVER;
        putSummoner(fakePlayerName, summoner);
    }

    /**
     * 由 EntityPlayerMPFake.createFake 调用（覆盖 `/player` 以外的生成路径）。
     * 非玩家来源（例如外层 execute/RCON 的命令来源）不会覆盖已有的更精确记录。
     */
    public static void recordSummonerFromCreateFake(String fakePlayerName, CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player != null) {
            putSummoner(fakePlayerName, new Summoner(player.getScoreboardName()));
        } else if (!SUMMONERS.containsKey(key(fakePlayerName))) {
            putSummoner(fakePlayerName, Summoner.SERVER);
        }
    }

    private static void putSummoner(String fakePlayerName, Summoner summoner) {
        SUMMONERS.put(key(fakePlayerName), summoner);
        save();
    }

    public static void removeSummoner(String fakePlayerName) {
        if (SUMMONERS.remove(key(fakePlayerName)) != null) {
            save();
        }
    }

    // --- 正在 placeNewPlayer 的假人（由 PlayerListFakeMessageMixin 调用） ---

    public static void beginJoin(ServerPlayer player) {
        JOINING.set(player);
    }

    public static void endJoin() {
        JOINING.remove();
    }

    public static ServerPlayer currentJoining() {
        return JOINING.get();
    }

    // --- 消息改写 ---

    public static Component decorateJoin(Component message, ServerPlayer fake) {
        if (!CarpetAddonSettings.fakePlayerJoinLeaveMessage) {
            return message;
        }
        return decorate(message, SUMMONERS.get(key(fake.getGameProfile().name())));
    }

    public static Component decorateLeave(Component message, ServerPlayer fake) {
        if (!CarpetAddonSettings.fakePlayerJoinLeaveMessage) {
            return message;
        }
        // 保留召唤者记录（持久化），重启后由其他方式恢复的假人仍可识别
        return decorate(message, SUMMONERS.get(key(fake.getGameProfile().name())));
    }

    private static Component decorate(Component message, Summoner summoner) {
        String summonerName;
        if (summoner == null) {
            summonerName = "未知";
        } else if (summoner.name() == null) {
            summonerName = "服务器";
        } else {
            summonerName = summoner.name();
        }

        if (CarpetAddonSettings.fakePlayerJoinLeaveMessageMode == FakePlayerMessageMode.INLINE) {
            // 直接拼接在原版黄色消息后面
            MutableComponent suffix = Component.literal("（假的，由 " + summonerName + " 召唤）")
                    .withStyle(ChatFormatting.GRAY);
            return Component.empty().append(message).append(suffix);
        }

        // tooltip 模式：保持原版消息文本（xxx加入了游戏 / xxx退出了游戏），只给玩家名添加悬停提示
        if (!(message.getContents() instanceof TranslatableContents contents)) {
            return message;
        }
        Object[] args = contents.getArgs();
        if (args.length == 0 || !(args[0] instanceof Component nameComponent)) {
            return message;
        }
        Component hover = Component.literal("假的\n由 " + summonerName + " 召唤");
        Object[] newArgs = args.clone();
        newArgs[0] = nameComponent.copy().withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)));
        return Component.translatable(contents.getKey(), newArgs).withStyle(message.getStyle());
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
