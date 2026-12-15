package dev.fastercreative.mixin;

import dev.fastercreative.DimensionSessions;
import dev.fastercreative.RealmGuard;
import dev.fastercreative.EntityRecoveryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class DimensionEntityMixin implements EntityRecoveryAccess {
    @Shadow protected abstract void unsetRemoved();
    @Override public void fasterCreative$clearRemoval() { unsetRemoved(); }
    @Inject(method = "setLevel", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$rejectDirectLevelReplacement(Level target, CallbackInfo callback) {
        var entity = (Entity) (Object) this;
        if (entity.level() instanceof ServerLevel && target instanceof ServerLevel destination
                && !DimensionSessions.permitsTravel(entity, destination)) { RealmGuard.rejected(entity); callback.cancel(); }
    }

    @Inject(method = "setLevel", at = @At("RETURN"))
    private void fasterCreative$verifyLevelReplacement(Level target, CallbackInfo callback) { RealmGuard.changed((Entity) (Object) this); }

    @Inject(method = "changeDimension", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$checkDimensionBoundary(DimensionTransition transition, CallbackInfoReturnable<Entity> callback) {
        if (!DimensionSessions.permitsTravel((Entity) (Object) this, transition.newLevel())) {
            RealmGuard.rejected((Entity) (Object) this); callback.setReturnValue(null);
        }
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z",
            at = @At("HEAD"), cancellable = true)
    private void fasterCreative$checkTeleportBoundary(ServerLevel target, double x, double y, double z,
                                                       Set<RelativeMovement> relative, float yaw, float pitch,
                                                       CallbackInfoReturnable<Boolean> callback) {
        if (!DimensionSessions.permitsTravel((Entity) (Object) this, target)) {
            RealmGuard.rejected((Entity) (Object) this); callback.setReturnValue(false);
        }
    }
}
