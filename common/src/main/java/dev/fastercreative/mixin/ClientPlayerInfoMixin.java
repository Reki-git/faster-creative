package dev.fastercreative.mixin;

import dev.fastercreative.client.ClientSkinAccess;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class ClientPlayerInfoMixin implements ClientSkinAccess {
    @Shadow private PlayerInfo playerInfo;
    @Unique private PlayerSkin fasterCreative$previousSkin;

    @Override
    public void fasterCreative$carrySkinFrom(AbstractClientPlayer previous) {
        playerInfo = null;
        var skin = previous.getSkin();
        if (!fasterCreative$isDefaultSkin(previous, skin)) {
            fasterCreative$previousSkin = skin;
        }
    }

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void fasterCreative$keepSkinDuringRoleLookup(CallbackInfoReturnable<PlayerSkin> callback) {
        if (fasterCreative$previousSkin != null
                && fasterCreative$isDefaultSkin((AbstractClientPlayer) (Object) this, callback.getReturnValue())) {
            callback.setReturnValue(fasterCreative$previousSkin);
        }
    }

    @Unique
    private static boolean fasterCreative$isDefaultSkin(AbstractClientPlayer player, PlayerSkin skin) {
        return skin.texture().equals(DefaultPlayerSkin.get(player.getUUID()).texture())
                || skin.texture().equals(DefaultPlayerSkin.get(player.getGameProfile()).texture());
    }
}
