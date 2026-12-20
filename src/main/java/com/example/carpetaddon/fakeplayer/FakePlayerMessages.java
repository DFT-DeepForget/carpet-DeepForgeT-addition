package com.example.carpetaddon.fakeplayer;

import com.example.carpetaddon.CarpetAddonSettings;
import com.example.carpetaddon.CarpetAddonSettings.FakePlayerMessageMode;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Carpet 假人（{@code carpet.patches.EntityPlayerMPFake}）加入/退出消息的
 * “假的 / 由 xxx 召唤”标记逻辑。
 *
 * <p>规则见 {@link CarpetAddonSettings#fakePlayerJoinLeaveMessage} 与
 * {@link CarpetAddonSettings#fakePlayerJoinLeaveMessageMode}。</p>
 */
public final class FakePlayerMessages {
    private FakePlayerMessages() {
    }

    /** 召唤者；{@code name == null} 表示服务器/控制台来源 */
    private record Summoner(String name) {
        private static final Summoner SERVER = new Summoner(null);
    }

    /** key = 假人名字（小写），只保存在内存中，服务器启动/关闭时清空 */
    private static final Map<String, Summoner> SUMMONERS = new ConcurrentHashMap<>();
    /** placeNewPlayer 执行期间正在加入的假人 */
    private static final ThreadLocal<ServerPlayer> JOINING = new ThreadLocal<>();

    // --- 召唤者记录（由 PlayerCommandMixin 在 /player <name> spawn 时调用） ---

    public static void recordSummoner(String fakePlayerName, CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player != null) {
            SUMMONERS.put(key(fakePlayerName), new Summoner(player.getScoreboardName()));
        } else {
            SUMMONERS.put(key(fakePlayerName), Summoner.SERVER);
        }
    }

    public static void removeSummoner(String fakePlayerName) {
        SUMMONERS.remove(key(fakePlayerName));
    }

    public static void clear() {
        SUMMONERS.clear();
        JOINING.remove();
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
        // 无论功能是否开启，退出时都清理召唤者记录
        Summoner summoner = SUMMONERS.remove(key(fake.getGameProfile().name()));
        if (!CarpetAddonSettings.fakePlayerJoinLeaveMessage) {
            return message;
        }
        return decorate(message, summoner);
    }

    private static Component decorate(Component message, Summoner summoner) {
        Component summonerComponent = summonerComponent(summoner);
        if (CarpetAddonSettings.fakePlayerJoinLeaveMessageMode == FakePlayerMessageMode.INLINE) {
            // 直接拼接在原版黄色消息后面
            MutableComponent suffix = Component
                    .translatableWithFallback("carpetaddon.fake_player.inline_suffix", "（假的，由 %s 召唤）", summonerComponent)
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
        Component hover = Component.empty()
                .append(Component.translatableWithFallback("carpetaddon.fake_player.fake", "假的"))
                .append(Component.literal("\n"))
                .append(Component.translatableWithFallback("carpetaddon.fake_player.summoned_by", "由 %s 召唤", summonerComponent));
        Object[] newArgs = args.clone();
        newArgs[0] = nameComponent.copy().withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)));
        return Component.translatable(contents.getKey(), newArgs).withStyle(message.getStyle());
    }

    private static Component summonerComponent(Summoner summoner) {
        if (summoner == null) {
            return Component.translatableWithFallback("carpetaddon.fake_player.unknown_summoner", "未知");
        }
        if (summoner.name() == null) {
            return Component.translatableWithFallback("carpetaddon.fake_player.server", "服务器");
        }
        return Component.literal(summoner.name());
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
