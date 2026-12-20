package com.example.carpetaddon.mixin;

import carpet.patches.EntityPlayerMPFake;
import com.example.carpetaddon.fakeplayer.FakePlayerMessages;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 拦截假人退出时的广播（ServerGamePacketListenerImpl.removePlayerFromWorld 中的
 * {@code broadcastSystemMessage(Component, boolean)}），
 * 把 “xxx退出了游戏” 的玩家名替换为带“假的 / 由 xxx 召唤”提示的版本。
 * Carpet 的假人连接是 NetHandlerPlayServerFake（继承 ServerGamePacketListenerImpl）。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerLeaveMixin {
    @Shadow
    public ServerPlayer player;

    @Redirect(method = "removePlayerFromWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void carpetaddon$replaceLeaveMessage(PlayerList playerList, Component message, boolean overlay) {
        if (this.player instanceof EntityPlayerMPFake) {
            playerList.broadcastSystemMessage(FakePlayerMessages.decorateLeave(message, this.player), overlay);
        } else {
            playerList.broadcastSystemMessage(message, overlay);
        }
    }
}
