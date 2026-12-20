package com.example.carpetaddon.mixin;

import carpet.patches.EntityPlayerMPFake;
import com.example.carpetaddon.fakeplayer.FakePlayerMessages;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 任何方式调用 Carpet 的 {@code EntityPlayerMPFake.createFake} 时，
 * 只要当前有命令来源（玩家/控制台/命令方块），就记录该假人的召唤者。
 */
@Mixin(EntityPlayerMPFake.class)
public abstract class EntityPlayerMPFakeCreateMixin {
    @Inject(method = "createFake", at = @At("HEAD"))
    private static void carpetaddon$recordSummoner(String username, MinecraftServer server, Vec3 pos,
                                                   double yaw, double pitch, ResourceKey<Level> dimensionId,
                                                   GameType gamemode, boolean flying,
                                                   CallbackInfoReturnable<Boolean> cir) {
        CommandSourceStack source = FakePlayerMessages.currentCommandSource();
        if (source != null) {
            FakePlayerMessages.recordSummonerFromCreateFake(username, source);
        }
    }
}
