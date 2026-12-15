package dev.fastercreative.mixin;

import dev.fastercreative.WorldSessions;
import dev.fastercreative.DimensionSessions;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.RealmGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @Unique private int fasterCreative$voidHits;

    @Inject(method = "hurt", at = @At("RETURN"))
    private void fasterCreative$rescueOnThirdVoidHit(DamageSource source, float damage, CallbackInfoReturnable<Boolean> callback) {
        var player = (ServerPlayer) (Object) this;
        if (callback.getReturnValueZ() && source.is(DamageTypes.FELL_OUT_OF_WORLD)
                && CreativeDimensions.canRescueFromVoid(player) && ++fasterCreative$voidHits >= 3) {
            fasterCreative$voidHits = 0;
            CreativeDimensions.rescueFromVoid(player);
        }
    }

    @Inject(method = "createCommonSpawnInfo", at = @At("HEAD"))
    private void fasterCreative$keepRoleIdentityOnRespawn(ServerLevel target,
            CallbackInfoReturnable<net.minecraft.network.protocol.game.CommonPlayerSpawnInfo> callback) {
        var player = (ServerPlayer) (Object) this;
        if (player.connection != null && RealmGuard.marked(player)) DimensionSessions.sendRole(player, true);
    }

    @Inject(method = "doTick", at = @At("HEAD"))
    private void fasterCreative$verifyRealmBeforeActions(CallbackInfo callback) {
        var player = (ServerPlayer) (Object) this;
        RealmGuard.beforeTick(player);
        if (player.getY() >= player.level().getMinBuildHeight() - 64) fasterCreative$voidHits = 0;
    }

    @Inject(method = "setGameMode", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$enforceCreative(GameType mode, CallbackInfoReturnable<Boolean> callback) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (RealmGuard.quarantined(player)) {
            if (mode != GameType.SPECTATOR) callback.setReturnValue(false);
        } else if (mode != GameType.CREATIVE && (WorldSessions.isChild(player.getServer()) || DimensionSessions.creative(player))) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "die", at = @At("TAIL"))
    private void fasterCreative$notifyDeath(DamageSource source, CallbackInfo callback) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (player.isDeadOrDying() && WorldSessions.parked(player)) {
            WorldSessions.died(player, player.getCombatTracker().getDeathMessage());
        }
    }

    @Inject(method = "doTick", at = @At("TAIL"))
    private void fasterCreative$holdPosition(CallbackInfo callback) {
        WorldSessions.hold((ServerPlayer) (Object) this);
        RealmGuard.afterTick((ServerPlayer) (Object) this);
    }

    @Inject(method = "changeDimension", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$keepParkedDimension(DimensionTransition transition, CallbackInfoReturnable<Entity> callback) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (WorldSessions.parked(player) || !DimensionSessions.permitsTravel(player, transition.newLevel())) {
            RealmGuard.rejected(player);
            callback.setReturnValue(null);
        }
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z",
            at = @At("HEAD"), cancellable = true)
    private void fasterCreative$keepParkedLocation(ServerLevel level, double x, double y, double z,
                                                    Set<RelativeMovement> relative, float yaw, float pitch,
                                                    CallbackInfoReturnable<Boolean> callback) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (WorldSessions.parked(player) || !DimensionSessions.permitsTravel(player, level)) {
            RealmGuard.rejected(player);
            callback.setReturnValue(false);
        }
    }

    @Redirect(method = "findRespawnPositionAndUseSpawnBlock", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel fasterCreative$resolveRespawnLevel(MinecraftServer server, ResourceKey<Level> key) {
        return CreativeDimensions.accessibleLevel(((ServerPlayer) (Object) this).serverLevel(), key);
    }

    @Redirect(method = "findRespawnPositionAndUseSpawnBlock", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;overworld()Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel fasterCreative$localRespawnFallback(MinecraftServer server) {
        return CreativeDimensions.respawnFallback(((ServerPlayer) (Object) this).serverLevel());
    }
}
