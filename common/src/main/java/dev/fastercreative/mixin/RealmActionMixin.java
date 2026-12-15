package dev.fastercreative.mixin;

import dev.fastercreative.RealmGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class RealmActionMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = {"handleContainerClick", "handleUseItemOn", "handleUseItem", "handlePlayerAction", "handleSetCreativeModeSlot", "handleInteract"},
            at = @At("HEAD"), cancellable = true)
    private void fasterCreative$noActionsDuringIllegalTravel(CallbackInfo callback) {
        if (!player.getServer().isSameThread()) return;
        if (RealmGuard.invalidLocation(player) || RealmGuard.quarantined(player)) {
            RealmGuard.changed(player);
            RealmGuard.rejected(player);
            callback.cancel();
        }
    }
}
