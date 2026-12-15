package dev.fastercreative.mixin;

import dev.fastercreative.WorldSessions;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.CreativeTerrain;
import dev.fastercreative.CreativeStructures;
import dev.fastercreative.DimensionSessions;
import dev.fastercreative.GeneratorItem;
import dev.fastercreative.PlayerRoles;
import dev.fastercreative.RealmGuard;
import java.util.function.BooleanSupplier;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.network.protocol.Packet;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void fasterCreative$generateRegions(BooleanSupplier time, CallbackInfo callback) {
        var level = (ServerLevel) (Object) this;
        if (CreativeDimensions.managed(level) && !level.players().isEmpty()) {
            GeneratorItem.tickPreviews(level);
            CreativeTerrain.tick(level);
            CreativeStructures.tick(level);
        }
    }

    @Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$rejectCrossGroupInsertion(Entity entity, CallbackInfoReturnable<Boolean> callback) {
        if (entity.level() instanceof ServerLevel
                && !DimensionSessions.permitsTravel(entity, (ServerLevel) (Object) this)) callback.setReturnValue(false);
    }

    @Inject(method = "addPlayer", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$rejectCrossGroupPlayerInsertion(net.minecraft.server.level.ServerPlayer player, CallbackInfo callback) {
        var target = (ServerLevel) (Object) this;
        if (!RealmGuard.mayAdd(player, target)) { RealmGuard.rejected(player); callback.cancel(); }
    }

    @Inject(method = "addPlayer", at = @At("RETURN"))
    private void fasterCreative$verifyPlayerInsertion(net.minecraft.server.level.ServerPlayer player, CallbackInfo callback) { RealmGuard.changed(player); }

    @Shadow @Final private PersistentEntitySectionManager<Entity> entityManager;
    @Unique private boolean fasterCreative$releasedDormantDragon;

    @Redirect(method = "saveLevelData", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/WorldData;setEndDragonFightData(Lnet/minecraft/world/level/dimension/end/EndDragonFight$Data;)V"))
    private void fasterCreative$saveLocalDragonFight(WorldData worldData, EndDragonFight.Data data) {
        var level = (ServerLevel) (Object) this;
        if (CreativeDimensions.isCreative(level.dimension()) && level.getLevelData() instanceof PrimaryLevelData local) {
            local.setEndDragonFightData(data);
        } else {
            worldData.setEndDragonFightData(data);
        }
    }

    @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$dimensionSeed(CallbackInfoReturnable<Long> callback) {
        var level = (ServerLevel) (Object) this;
        if (CreativeDimensions.isCreative(level.dimension()) && level.getLevelData() instanceof PrimaryLevelData data) {
            callback.setReturnValue(data.worldGenOptions().seed());
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$pauseEmptyDimensions(BooleanSupplier hasTimeLeft, CallbackInfo callback) {
        var level = (ServerLevel) (Object) this;
        if (CreativeDimensions.dormant(level)) {
            if (!fasterCreative$releasedDormantDragon && level.getDragonFight() != null) {
                // The normal fight tick removes this non-expiring ticket after players leave.
                // Pausing the level skips that tick, so release both the ticket and player references here.
                ((EndDragonFightAccess) level.getDragonFight()).fasterCreative$dragonEvent().removeAllPlayers();
                level.getChunkSource().removeRegionTicket(TicketType.DRAGON, new ChunkPos(0, 0), 9, Unit.INSTANCE);
                fasterCreative$releasedDormantDragon = true;
            }
            level.getChunkSource().tick(hasTimeLeft, false);
            entityManager.tick();
            callback.cancel();
        } else {
            fasterCreative$releasedDormantDragon = false;
        }
    }

    @Inject(method = "setChunkForced", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$noPermanentCreativeChunkLoad(int x, int z, boolean add,
                                                              CallbackInfoReturnable<Boolean> callback) {
        var level = (ServerLevel) (Object) this;
        if (add && (WorldSessions.isChild(level.getServer()) || CreativeDimensions.isCreative(level.dimension()))) {
            callback.setReturnValue(false);
        }
    }

    @Redirect(method = {"getMapData", "setMapData"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;overworld()Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel fasterCreative$mapGroup(net.minecraft.server.MinecraftServer server) {
        var level = (ServerLevel) (Object) this;
        if (CreativeDimensions.isCreative(level.dimension())) {
            var group = CreativeDimensions.accessibleLevels(level);
            return group.isEmpty() ? level : group.getFirst();
        }
        return server.overworld();
    }

    @Redirect(method = "setDefaultSpawnPos", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/players/PlayerList;broadcastAll(Lnet/minecraft/network/protocol/Packet;)V"))
    private void fasterCreative$localSpawnNotification(PlayerList players, Packet<?> packet) {
        var level = (ServerLevel) (Object) this;
        for (var player : players.getPlayers()) {
            if (CreativeDimensions.isCreative(level.dimension()) ? player.serverLevel() == level
                    : CreativeDimensions.compatible(level, player.serverLevel())) {
                player.connection.send(packet);
            }
        }
    }
}
