package dev.fastercreative.mixin;

import com.mojang.authlib.GameProfile;
import dev.fastercreative.DimensionSessions;
import dev.fastercreative.PlayerRoles;
import net.minecraft.client.server.IntegratedPlayerList;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(IntegratedPlayerList.class)
abstract class IntegratedRoleSaveMixin {
    @Redirect(method = "save", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/server/IntegratedServer;isSingleplayerOwner(Lcom/mojang/authlib/GameProfile;)Z"))
    private boolean fasterCreative$protectMainOwnerSave(IntegratedServer server, GameProfile profile, ServerPlayer player) {
        return !PlayerRoles.creative(player) && server.isSingleplayerOwner(profile);
    }
}
