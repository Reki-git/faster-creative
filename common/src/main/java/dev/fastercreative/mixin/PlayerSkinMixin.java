package dev.fastercreative.mixin;

import com.mojang.authlib.GameProfile;
import dev.fastercreative.RoleProfiles;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(PlayerInfo.class)
abstract class PlayerSkinMixin {
    @ModifyVariable(method = "createSkinLookup", at = @At("HEAD"), argsOnly = true)
    private static GameProfile fasterCreative$useAccountSkin(GameProfile profile) {
        return RoleProfiles.skinProfile(profile);
    }
}
