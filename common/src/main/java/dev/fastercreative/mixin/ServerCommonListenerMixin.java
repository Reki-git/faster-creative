package dev.fastercreative.mixin;

import dev.fastercreative.WorldSessions;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ServerCommonListenerMixin {
    @Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$keepMainServer(DisconnectionDetails details, CallbackInfo callback) {
        if ((Object) this instanceof ServerGamePacketListenerImpl listener) {
            boolean parked = WorldSessions.parked(listener.player);
            WorldSessions.disconnected(listener.player);
            if (parked) {
                callback.cancel();
            }
        }
    }
}
