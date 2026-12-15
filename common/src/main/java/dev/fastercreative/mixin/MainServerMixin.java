package dev.fastercreative.mixin;

import dev.fastercreative.ChildProcess;
import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.CreativeMemoryDiagnostics;
import dev.fastercreative.RealmGuard;
import dev.fastercreative.WorldSessions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import java.util.stream.StreamSupport;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
abstract class MainServerMixin {
    @Shadow @Final private Map<ResourceKey<Level>, ServerLevel> levels;
    @Shadow @Final private Executor executor;
    @Shadow @Final protected LevelStorageSource.LevelStorageAccess storageSource;

    @Inject(method = "getLevel", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$hideCreativeLookup(ResourceKey<Level> key, CallbackInfoReturnable<ServerLevel> callback) {
        if (key != null && CreativeDimensions.isCreative(key)) callback.setReturnValue(null);
    }

    @Inject(method = "levelKeys", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$hideCreativeKeys(CallbackInfoReturnable<Set<ResourceKey<Level>>> callback) {
        if (levels.keySet().stream().noneMatch(CreativeDimensions::isCreative)) return;
        callback.setReturnValue(levels.keySet().stream().filter(key -> !CreativeDimensions.isCreative(key))
                .collect(java.util.stream.Collectors.toUnmodifiableSet()));
    }

    @Inject(method = "getAllLevels", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$hideCreativeLevels(CallbackInfoReturnable<Iterable<ServerLevel>> callback) {
        if (levels.keySet().stream().noneMatch(CreativeDimensions::isCreative)) return;
        callback.setReturnValue(levels.values().stream().filter(level -> !CreativeDimensions.isCreative(level.dimension())).toList());
    }

    @Redirect(method = {"saveAllChunks", "stopServer", "pollTaskInternal", "forceTimeSynchronization"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"))
    private Iterable<ServerLevel> fasterCreative$serviceAllLevels(MinecraftServer server) {
        return levels.values();
    }

    @Redirect(method = "tickChildren", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"), require = 0)
    private Iterable<ServerLevel> fasterCreative$tickHiddenLevels(MinecraftServer server) {
        // Fabric uses this iterator for ticking. NeoForge uses its own internal world array.
        return levels.values();
    }

    @Inject(method = "loadLevel", at = @At("HEAD"))
    private void fasterCreative$configureChild(CallbackInfo callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (WorldSessions.isChild(server)) {
            ChildProcess.configureWorld(server);
        }
    }

    @Redirect(method = "createLevels", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;setInitialSpawn(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/storage/ServerLevelData;ZZ)V"))
    private void fasterCreative$deferInitialSpawn(ServerLevel level, ServerLevelData data, boolean bonusChest, boolean debug) {
        if (!WorldSessions.isChild(level.getServer())) {
            WorldSpawnAccess.fasterCreative$setInitialSpawn(level, data, bonusChest, debug);
        }
    }

    @Redirect(method = "createLevels", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/ServerLevelData;setInitialized(Z)V"))
    private void fasterCreative$preservePendingSpawn(ServerLevelData data, boolean initialized) {
        if (!WorldSessions.isChild((MinecraftServer) (Object) this)) {
            data.setInitialized(initialized);
        }
    }

    @Inject(method = "prepareLevels", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$skipSpawnPreload(ChunkProgressListener progress, CallbackInfo callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (WorldSessions.isChild(server)) {
            progress.stop();
            server.setDifficulty(server.getWorldData().getDifficulty(), true);
            callback.cancel();
        }
    }

    @Inject(method = "loadLevel", at = @At("TAIL"))
    private void fasterCreative$loadChild(CallbackInfo callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (!WorldSessions.isChild(server)) CreativeDimensions.load(server, executor, storageSource, levels);
    }

    @Inject(method = "saveAllChunks", at = @At("HEAD"))
    private void fasterCreative$saveDimensions(boolean quiet, boolean flush, boolean force,
                                                CallbackInfoReturnable<Boolean> callback) {
        CreativeDimensions.beforeSave((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("TAIL"))
    private void fasterCreative$forgetDimensions(CallbackInfo callback) {
        CreativeMemoryDiagnostics.stopped((MinecraftServer) (Object) this);
        RealmGuard.stopped((MinecraftServer) (Object) this);
        CreativeDimensions.stopped((MinecraftServer) (Object) this);
    }

    @Redirect(method = "updateMobSpawningFlags", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getAllLevels()Ljava/lang/Iterable;"))
    private Iterable<ServerLevel> fasterCreative$keepDifficultyLocal(MinecraftServer server) {
        return StreamSupport.stream(server.getAllLevels().spliterator(), false)
                .filter(level -> !CreativeDimensions.isCreative(level.dimension())).toList();
    }

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void fasterCreative$expirePendingSessions(java.util.function.BooleanSupplier hasTimeLeft,
                                                      CallbackInfo callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        CreativeMemoryDiagnostics.tick(server);
        RealmGuard.tick(server);
        if (WorldSessions.isChild(server)) {
            ChildProcess.tick(server);
        } else {
            WorldSessions.refresh(server);
        }
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void fasterCreative$stopChild(CallbackInfo callback) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (WorldSessions.isChild(server)) {
            ChildProcess.stopping();
        } else {
            WorldSessions.stopping(server);
        }
    }

    @ModifyVariable(method = "setDefaultGameType", at = @At("HEAD"), argsOnly = true)
    private GameType fasterCreative$lockDefaultGameType(GameType mode) {
        return WorldSessions.isChild((MinecraftServer) (Object) this) ? GameType.CREATIVE : mode;
    }
}
