package dev.fastercreative.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLoginPacketListenerImpl.class)
abstract class DimensionLoginMixin {
    @Shadow @Final private MinecraftServer server;

    @Inject(method = "isPlayerAlreadyInWorld", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$waitForEitherRole(GameProfile profile, CallbackInfoReturnable<Boolean> callback) {
        var found = server.getPlayerList().getPlayers().stream()
                .anyMatch(player -> player.getGameProfile().getId().equals(profile.getId()));
        if (found) callback.setReturnValue(true);
    }
}
