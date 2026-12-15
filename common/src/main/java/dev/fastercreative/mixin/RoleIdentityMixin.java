package dev.fastercreative.mixin;

import com.mojang.authlib.GameProfile;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.CreativeRoleAccess;
import dev.fastercreative.PlayerRoles;
import dev.fastercreative.DimensionSessions;
import dev.fastercreative.RealmGuard;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class RoleIdentityMixin implements CreativeRoleAccess {
    @Unique private boolean fasterCreative$creativeRole;
    @Unique private UUID fasterCreative$creativeStorageId;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fasterCreative$roleIdentity(Level level, BlockPos spawn, float angle, GameProfile profile, CallbackInfo callback) {
        fasterCreative$creativeRole = !level.isClientSide && DimensionSessions.constructingCreative(profile);
        if (fasterCreative$creativeRole && level instanceof ServerLevel serverLevel) {
            var identity = PlayerRoles.storageIdentity(profile.getId(), true);
            fasterCreative$creativeStorageId = PlayerRoles.creativeStorageIdentity(serverLevel, identity);
            ((Player) (Object) this).setUUID(identity);
        }
    }

    @Override
    public boolean fasterCreative$creativeRole() {
        return fasterCreative$creativeRole;
    }

    @Override
    public void fasterCreative$setCreativeRole(boolean creative) {
        fasterCreative$creativeRole = creative;
    }

    @Override public UUID fasterCreative$creativeStorageId() { return fasterCreative$creativeStorageId; }
    @Override public void fasterCreative$setCreativeStorageId(UUID id) { fasterCreative$creativeStorageId = id; }

    @Redirect(method = "actuallyHurt", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;setHealth(F)V"))
    private void fasterCreative$surviveUntilVoidRescue(Player player, float health, DamageSource source, float damage) {
        if (health <= 0 && source.is(DamageTypes.FELL_OUT_OF_WORLD) && player instanceof ServerPlayer serverPlayer
                && CreativeDimensions.canRescueFromVoid(serverPlayer)) {
            health = Math.min(1, player.getHealth());
        }
        player.setHealth(health);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void fasterCreative$saveRoleMarker(CompoundTag tag, CallbackInfo callback) {
        tag.putString("faster_creative:role", fasterCreative$creativeRole ? "creative" : "survival");
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$noCreativeDropsDuringEscape(net.minecraft.world.item.ItemStack stack, boolean random, boolean retainOwner,
            CallbackInfoReturnable<net.minecraft.world.entity.item.ItemEntity> callback) {
        if ((Object) this instanceof net.minecraft.server.level.ServerPlayer player && RealmGuard.quarantined(player)) {
            callback.setReturnValue(null);
        }
    }
}
