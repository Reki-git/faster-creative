package dev.fastercreative.mixin;

import com.mojang.authlib.GameProfile;
import dev.fastercreative.RoleProfiles;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientboundPlayerInfoUpdatePacket.Entry.class)
abstract class RolePlayerInfoPacketMixin {
    @Redirect(method = "<init>(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerPlayer;getGameProfile()Lcom/mojang/authlib/GameProfile;"))
    private static GameProfile fasterCreative$usePacketIdentity(ServerPlayer player) {
        // Singleplayer can deliver the packet object directly without the codec rebuilding the profile.
        return RoleProfiles.playerInfoProfile(player.getGameProfile(), player.getUUID());
    }
}
