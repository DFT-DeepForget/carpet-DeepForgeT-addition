package com.example.carpetaddon.mixin;

import com.example.carpetaddon.fakeplayer.FakePlayerMessages;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.execution.ExecutionContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * 在命令执行期间记录当前命令来源。<br>
 * 这样任何命令（包括 /player、其他附属的命令、函数等）里调用
 * {@code EntityPlayerMPFake.createFake} 生成假人时，都能知道是谁召唤的。
 */
@Mixin(Commands.class)
public abstract class CommandsCommandContextMixin {
    @Inject(method = "executeCommandInContext", at = @At("HEAD"))
    private static void carpetaddon$pushSource(CommandSourceStack source,
                                               Consumer<ExecutionContext<CommandSourceStack>> task,
                                               CallbackInfo ci) {
        FakePlayerMessages.pushCommandSource(source);
    }

    @Inject(method = "executeCommandInContext", at = @At("RETURN"))
    private static void carpetaddon$popSource(CommandSourceStack source,
                                              Consumer<ExecutionContext<CommandSourceStack>> task,
                                              CallbackInfo ci) {
        FakePlayerMessages.popCommandSource();
    }
}
