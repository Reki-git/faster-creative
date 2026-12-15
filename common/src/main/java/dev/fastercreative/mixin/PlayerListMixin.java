package dev.fastercreative.mixin;

import com.mojang.authlib.GameProfile;
import dev.fastercreative.ChildProcess;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.DimensionSessions;
import dev.fastercreative.PlayerRoles;
import dev.fastercreative.RealmGuard;
import dev.fastercreative.WorldSessions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "canPlayerLogin", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$rejectRoleUUIDCollision(java.net.SocketAddress address, GameProfile profile,
            CallbackInfoReturnable<net.minecraft.network.chat.Component> callback) {
        if (RealmGuard.accountCollision(((PlayerList) (Object) this).getServer(), profile.getId()))
            callback.setReturnValue(net.minecraft.network.chat.Component.translatable("faster_creative.uuid_collision"));
    }
    @Redirect(method = "getPlayerStats", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;getUUID()Ljava/util/UUID;"))
    private UUID fasterCreative$roleStatistics(Player player) {
        return PlayerRoles.storageIdentity(player);
    }

    @Redirect(method = {"getPlayerAdvancements", "save"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerPlayer;getUUID()Ljava/util/UUID;"))
    private UUID fasterCreative$roleProgress(ServerPlayer player) {
        return PlayerRoles.storageIdentity(player);
    }

    @Inject(method = "remove", at = @At("TAIL"))
    private void fasterCreative$releaseRoleCaches(ServerPlayer player, CallbackInfo callback) {
        var list = (PlayerList) (Object) this;
        if (list.getPlayer(player.getUUID()) != null) return;
        var access = (DimensionPlayerListAccess) list;
        var identity = PlayerRoles.storageIdentity(player);
        access.fasterCreative$stats().remove(identity);
        access.fasterCreative$advancements().remove(identity);
        RealmGuard.removed(player);
    }

    @Inject(method = "setViewDistance", at = @At("RETURN"))
    private void fasterCreative$updateCreativeViewDistance(int distance, CallbackInfo callback) {
        CreativeDimensions.updateCreativeViewDistance(((PlayerList) (Object) this).getServer(), distance);
    }

    @Inject(method = "setSimulationDistance", at = @At("RETURN"))
    private void fasterCreative$updateCreativeSimulationDistance(int distance, CallbackInfo callback) {
        CreativeDimensions.updateCreativeSimulationDistance(((PlayerList) (Object) this).getServer(), distance);
    }

    @Redirect(method = "disconnectAllPlayersWithProfile", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerPlayer;getUUID()Ljava/util/UUID;"))
    private UUID fasterCreative$disconnectByLoginIdentity(ServerPlayer player) {
        return player.getGameProfile().getId();
    }

    @Redirect(method = "respawn", at = @At(value = "NEW", target =
            "(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;Lnet/minecraft/server/level/ClientInformation;)Lnet/minecraft/server/level/ServerPlayer;"))
    private ServerPlayer fasterCreative$respawnWithRole(MinecraftServer server, ServerLevel target,
                                                       GameProfile profile, ClientInformation information) {
        return DimensionSessions.createRole(server, target, profile, information);
    }

    @Redirect(method = "sendLevelInfo", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;getWorldBorder()Lnet/minecraft/world/level/border/WorldBorder;"))
    private WorldBorder fasterCreative$dimensionBorder(ServerLevel overworld, ServerPlayer player, ServerLevel destination) {
        return DimensionSessions.creative(player) ? destination.getWorldBorder() : overworld.getWorldBorder();
    }

    @Redirect(method = "load", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/WorldData;getLoadedPlayerTag()Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag fasterCreative$loadReturningOwner(WorldData data, ServerPlayer player) {
        CompoundTag tag = WorldSessions.returningOwnerData(player);
        return tag == null ? data.getLoadedPlayerTag() : tag.copy();
    }

    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void fasterCreative$joined(Connection connection, ServerPlayer player, CommonListenerCookie cookie,
                                       CallbackInfo callback) {
        WorldSessions.joined(connection, player);
    }

    @Inject(method = "getPlayerForLogin", at = @At("HEAD"))
    private void fasterCreative$initialSpawn(GameProfile profile, ClientInformation information,
                                            CallbackInfoReturnable<ServerPlayer> callback) {
        MinecraftServer server = ((PlayerList) (Object) this).getServer();
        if (WorldSessions.isChild(server)) ChildProcess.firstSpawn(server);
    }
}
