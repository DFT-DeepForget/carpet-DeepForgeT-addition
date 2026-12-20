package com.example.carpetaddon.mixin;

import carpet.CarpetServer;
import carpet.api.settings.SettingsManager;
import carpet.utils.Messenger;
import com.example.carpetaddon.CarpetAddonExtension;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 在 /carpet 输出末尾追加附属名字和版本（仅主设置管理器），
 * 与 Carpet 自身输出的 “Carpet Mod version: x” 格式一致。
 */
@Mixin(SettingsManager.class)
public abstract class SettingsManagerVersionMixin {
    @Inject(method = "listAllSettings", at = @At("RETURN"))
    private void carpetaddon$appendVersion(CommandSourceStack source, CallbackInfoReturnable<Integer> cir) {
        if ((Object) this == CarpetServer.settingsManager) {
            Messenger.m(source, "g " + CarpetAddonExtension.FANCY_NAME + " version: " + CarpetAddonExtension.modVersion());
        }
    }
}
