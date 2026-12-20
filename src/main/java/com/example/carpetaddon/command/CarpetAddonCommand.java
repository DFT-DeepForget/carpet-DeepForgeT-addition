package com.example.carpetaddon.command;

import com.example.carpetaddon.CarpetAddonExtension;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * 挂在 Carpet 的 SettingsManager 命令根节点 /carpetaddon 下的示例子命令。
 */
public final class CarpetAddonCommand {
    private CarpetAddonCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> hello = Commands.literal("hello")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal("Hello from Carpet Addon!"), false);
                    return 1;
                });

        // Carpet 会先注册 /carpetaddon（SettingsManager#registerCommand），这里把 hello 挂到同一字面量节点下。
        CommandNode<CommandSourceStack> existing = dispatcher.getRoot().getChild(CarpetAddonExtension.MANAGER_ID);
        if (existing instanceof LiteralCommandNode<CommandSourceStack> literal) {
            literal.addChild(hello.build());
        } else {
            // 兜底：Brigadier 对同名根字面量做子节点合并，不会覆盖 Carpet 已注册的 executes 与子命令。
            dispatcher.register(Commands.literal(CarpetAddonExtension.MANAGER_ID).then(hello));
        }
    }
}
