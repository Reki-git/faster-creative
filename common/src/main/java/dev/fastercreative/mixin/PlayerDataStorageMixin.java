package dev.fastercreative.mixin;

import dev.fastercreative.PlayerRoles;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.FasterCreative;
import dev.fastercreative.RoleStateStorage;
import dev.fastercreative.RealmGuard;
import java.io.File;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayerDataStorage.class, priority = 2000)
abstract class PlayerDataStorageMixin {
    @Shadow @Final private File playerDir;

    @Inject(method = "save", at = @At("HEAD"), cancellable = true, order = 100)
    private void fasterCreative$commitRoleBeforeAsyncSaves(Player player, CallbackInfo callback) {
        if (!(player instanceof ServerPlayer connected) || !CreativeDimensions.enabled(connected.getServer())) return;
        if (RealmGuard.invalidLocation(connected)) {
            RealmGuard.rejected(connected);
            callback.cancel();
            return;
        }
        try {
            var tag = player.saveWithoutId(new CompoundTag());
            tag.putUUID("faster_creative:account", player.getGameProfile().getId());
            var identity = PlayerRoles.storageIdentity(player).toString();
            RoleStateStorage.write(playerDir.toPath().resolve(identity + ".dat"), tag);
            FasterCreative.playerSaved.accept(connected, playerDir, identity);
            callback.cancel();
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("Could not commit the player's role data; switching must stop", failure);
        }
    }

    @Redirect(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;getStringUUID()Ljava/lang/String;"))
    private String fasterCreative$separateRoleStorage(Player player) {
        return PlayerRoles.storageIdentity(player).toString();
    }
}
