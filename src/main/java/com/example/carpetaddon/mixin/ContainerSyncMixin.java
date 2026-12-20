package com.example.carpetaddon.mixin;

import com.example.carpetaddon.InventorySync;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundContainerSlotStateChangedPacket;
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家在容器/物品栏里操作后立即触发一次完整同步（同一刻只发一次），
 * 不用等待周期同步，解决“推送慢”。只处理真实玩家（假人在 InventorySync 中跳过）。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ContainerSyncMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleContainerClick", at = @At("RETURN"))
    private void carpetaddon$syncAfterClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        InventorySync.syncNow(this.player);
    }

    @Inject(method = "handleContainerClose", at = @At("RETURN"))
    private void carpetaddon$syncAfterClose(ServerboundContainerClosePacket packet, CallbackInfo ci) {
        InventorySync.syncNow(this.player);
    }

    @Inject(method = "handleSetCreativeModeSlot", at = @At("RETURN"))
    private void carpetaddon$syncAfterCreativeSlot(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
        InventorySync.syncNow(this.player);
    }

    @Inject(method = "handlePlaceRecipe", at = @At("RETURN"))
    private void carpetaddon$syncAfterPlaceRecipe(ServerboundPlaceRecipePacket packet, CallbackInfo ci) {
        InventorySync.syncNow(this.player);
    }

    @Inject(method = "handleContainerButtonClick", at = @At("RETURN"))
    private void carpetaddon$syncAfterButtonClick(ServerboundContainerButtonClickPacket packet, CallbackInfo ci) {
        InventorySync.syncNow(this.player);
    }

    @Inject(method = "handleContainerSlotStateChanged", at = @At("RETURN"))
    private void carpetaddon$syncAfterSlotStateChanged(ServerboundContainerSlotStateChangedPacket packet, CallbackInfo ci) {
        InventorySync.syncNow(this.player);
    }
}
