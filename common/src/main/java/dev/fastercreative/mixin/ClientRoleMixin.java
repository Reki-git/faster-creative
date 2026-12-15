package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.PlayerRoles;
import dev.fastercreative.client.ClientSessions;
import dev.fastercreative.client.ClientSkinAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPacketListener.class)
abstract class ClientRoleMixin {
    @Redirect(method = "handleRespawn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/player/LocalPlayer;setId(I)V"))
    private void fasterCreative$initializeRole(LocalPlayer player, int entityId) {
        var previous = Minecraft.getInstance().player;
        var identity = ClientSessions.takePendingRole();
        boolean creative = CreativeDimensions.isCreative(player.level().dimension());
        if (identity == null && (creative || CreativeDimensions.isCreative(previous.level().dimension()))) {
            identity = PlayerRoles.storageIdentity(player.getGameProfile().getId(), creative);
        }
        if (identity != null) {
            player.setUUID(identity);
            ((ClientSkinAccess) player).fasterCreative$carrySkinFrom(previous);
        }
        player.setId(entityId);
    }
}
