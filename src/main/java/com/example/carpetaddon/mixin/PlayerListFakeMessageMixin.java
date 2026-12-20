package com.example.carpetaddon.mixin;

import carpet.patches.EntityPlayerMPFake;
import com.example.carpetaddon.fakeplayer.FakePlayerMessages;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 拦截假人加入时的广播（PlayerList.placeNewPlayer 中的
 * {@code broadcastSystemMessage(Component, boolean)}），
 * 把 “xxx加入了游戏” 的玩家名替换为带“假的 / 由 xxx 召唤”提示的版本。
 */
@Mixin(PlayerList.class)
public abstract class PlayerListFakeMessageMixin {
    @Inject(method = "placeNewPlayer", at = @At("HEAD"))
    private void carpetaddon$markFakeJoin(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        if (player instanceof EntityPlayerMPFake) {
            FakePlayerMessages.beginJoin(player);
        } else {
            FakePlayerMessages.endJoin();
        }
    }

    @Inject(method = "placeNewPlayer", at = @At("RETURN"))
    private void carpetaddon$clearFakeJoin(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        FakePlayerMessages.endJoin();
    }

    @Redirect(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void carpetaddon$replaceJoinMessage(PlayerList playerList, Component message, boolean overlay) {
        ServerPlayer fake = FakePlayerMessages.currentJoining();
        if (fake != null) {
            playerList.broadcastSystemMessage(FakePlayerMessages.decorateJoin(message, fake), overlay);
        } else {
            playerList.broadcastSystemMessage(message, overlay);
        }
    }
}
