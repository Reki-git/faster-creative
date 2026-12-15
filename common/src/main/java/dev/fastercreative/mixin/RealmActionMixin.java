package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.RealmGuard;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class RealmActionMixin {
    @Shadow public ServerPlayer player;

    @Redirect(method = "handleTeleportToEntityPacket", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"))
    private Iterable<ServerLevel> fasterCreative$localSpectatorTargets(MinecraftServer server) {
        if (!RealmGuard.marked(player)) return server.getAllLevels();
        return CreativeDimensions.managed(player.serverLevel()) && !RealmGuard.quarantined(player)
                ? List.of(player.serverLevel()) : List.of();
    }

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
