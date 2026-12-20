package com.example.carpetaddon.mixin;

import carpet.commands.PlayerCommand;
import com.example.carpetaddon.fakeplayer.FakePlayerMessages;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 记录 /player &lt;name&gt; spawn ... 的召唤者，供假人加入/退出消息显示
 * “由 xxx 召唤”。只捕获 Carpet 的 /player 命令；shadow/其他方式生成的假人
 * 没有记录，显示为“未知”。
 */
@Mixin(PlayerCommand.class)
public abstract class PlayerCommandMixin {
    @Inject(method = "spawn(Lcom/mojang/brigadier/context/CommandContext;)I", at = @At("HEAD"))
    private static void carpetaddon$recordSummoner(CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Integer> cir) {
        FakePlayerMessages.recordSummoner(StringArgumentType.getString(context, "player"), context.getSource());
    }

    @Inject(method = "spawn(Lcom/mojang/brigadier/context/CommandContext;)I", at = @At("RETURN"))
    private static void carpetaddon$dropFailedSpawn(CommandContext<CommandSourceStack> context, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() != 1) {
            FakePlayerMessages.removeSummoner(StringArgumentType.getString(context, "player"));
        }
    }
}
