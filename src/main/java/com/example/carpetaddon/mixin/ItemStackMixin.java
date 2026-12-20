package com.example.carpetaddon.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    /** 无害占位注入：位于 getCount() 头部，不读取/不修改任何状态，也不取消调用 */
    @Inject(method = "getCount", at = @At("HEAD"))
    private void carpetaddon$onGetCount(CallbackInfoReturnable<Integer> cir) {
        // no-op
    }
}
