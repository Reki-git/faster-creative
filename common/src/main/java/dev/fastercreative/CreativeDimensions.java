package dev.fastercreative;

import dev.fastercreative.api.FasterCreativeApi.Result;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.HolderSet;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;

public final class CreativeDimensions {
    private record CreativeDimension(ServerLevel level, CreativeDimensionData data, UUID generation) {}
    private static final class CreativeWorld {
        final Executor executor;
        final LevelStorageSource.LevelStorageAccess storage;
        final Map<ResourceKey<Level>, ServerLevel> levels;
        CreativeDimension active;
        UUID owner;
        boolean rebuilding;

        CreativeWorld(Executor executor, LevelStorageSource.LevelStorageAccess storage, Map<ResourceKey<Level>, ServerLevel> levels) {
            this.executor = executor;
            this.storage = storage;
            this.levels = levels;
        }
    }

    private static final Map<MinecraftServer, CreativeWorld> WORLDS = new WeakHashMap<>();
    private static final String PATH = "creative/";
    private static final String COPY_PATH = PATH + "worlds/";
    public static final ResourceKey<Level> FLAT_LEVEL = ResourceKey.create(Registries.DIMENSION, FasterCreative.id(PATH + "flat"));
    private static final ChunkProgressListener PROGRESS = new ChunkProgressListener() {
        @Override public void updateSpawnPos(ChunkPos chunk) {}
        @Override public void onStatusChange(ChunkPos chunk, ChunkStatus status) {}
        @Override public void start() {}
        @Override public void stop() {}
    };

    private CreativeDimensions() {}

    public static boolean isCreative(ResourceKey<Level> dimension) {
        var location = dimension.location();
        return location.getNamespace().equals(FasterCreative.MOD_ID) && location.getPath().startsWith(PATH);
    }

    public static ResourceLocation copiedDimension(ResourceLocation id) {
        if (!id.getNamespace().equals(FasterCreative.MOD_ID) || !id.getPath().startsWith(COPY_PATH)) return null;
        String path = id.getPath().substring(COPY_PATH.length());
        int separator = path.indexOf('/');
        return separator < 0 ? null : ResourceLocation.tryBuild(path.substring(0, separator), path.substring(separator + 1));
    }

    public static boolean compatible(Level from, Level to) {
        return from != null && to != null && isCreative(from.dimension()) == isCreative(to.dimension())
                && (!(from instanceof ServerLevel source) || !(to instanceof ServerLevel target)
                        || source.getServer() == target.getServer());
    }

    static List<ServerLevel> levels(MinecraftServer server) {
        var world = WORLDS.get(server);
        return world == null ? List.of() : List.of(world.active.level());
    }

    public static boolean enabled(MinecraftServer server) {
        return WORLDS.containsKey(server);
    }

    public static boolean managed(ServerLevel level) {
        var world = WORLDS.get(level.getServer());
        return world != null && world.active.level() == level;
    }

    static UUID generation(ServerLevel level) {
        return managed(level) ? WORLDS.get(level.getServer()).active.generation() : null;
    }

    static boolean rebuilding(MinecraftServer server) {
        var world = WORLDS.get(server);
        return world != null && world.rebuilding;
    }

    public static boolean canManage(ServerPlayer player) {
        var server = player.getServer();
        var profile = player.getGameProfile();
        if (!server.isDedicatedServer()) return server.isSingleplayerOwner(profile);
        var world = WORLDS.get(server);
        return world != null && profile.getId().equals(world.owner);
    }

    static void assignOwner(MinecraftServer server, UUID owner) throws IOException {
        CreativeWorldStorage.owner(server.getWorldPath(LevelResource.ROOT), owner);
        var world = WORLDS.get(server);
        if (world != null) world.owner = owner;
    }

    static void rulesConfigured(ServerLevel level, net.minecraft.nbt.CompoundTag rules) {
        var world = WORLDS.get(level.getServer()).active;
        world.data().configuredRules(rules);
        world.data().capture(level);
    }

    public static void updateCreativeViewDistance(MinecraftServer server, int distance) {
        levels(server).forEach(level -> level.getChunkSource().setViewDistance(distance));
    }

    public static void updateCreativeSimulationDistance(MinecraftServer server, int distance) {
        levels(server).forEach(level -> level.getChunkSource().setSimulationDistance(distance));
    }

    static ServerLevel findCreativeLevel(MinecraftServer server, ResourceKey<Level> key) {
        return levels(server).stream().filter(level -> level.dimension().equals(key)).findFirst().orElse(null);
    }

    public static List<ServerLevel> accessibleLevels(ServerLevel source) {
        if (source == null) return List.of();
        if (isCreative(source.dimension())) return levels(source.getServer());
        var result = new java.util.ArrayList<ServerLevel>();
        for (var level : source.getServer().getAllLevels()) {
            if (compatible(source, level)) result.add(level);
        }
        return List.copyOf(result);
    }

    public static ServerLevel accessibleLevel(ServerLevel source, ResourceKey<Level> key) {
        if (source == null || key == null || isCreative(source.dimension()) != isCreative(key)) return null;
        return isCreative(key) ? findCreativeLevel(source.getServer(), key) : source.getServer().getLevel(key);
    }

    public static ResourceKey<Level> portalDimension(ServerLevel level) {
        return managed(level) ? Level.OVERWORLD : level.dimension();
    }

    public static ServerLevel portalTarget(ServerLevel origin, ResourceKey<Level> vanillaTarget) {
        if (!isCreative(origin.dimension())) return accessibleLevel(origin, vanillaTarget);
        return vanillaTarget.equals(Level.OVERWORLD) ? findCreativeLevel(origin.getServer(), FLAT_LEVEL) : null;
    }

    public static ServerLevel respawnFallback(ServerLevel origin) {
        var overworld = portalTarget(origin, Level.OVERWORLD);
        var target = overworld == null ? origin : overworld;
        if (isCreative(target.dimension())) prepareSpawn(target);
        return target;
    }

    public static boolean dormant(ServerLevel level) {
        return managed(level) && level.players().isEmpty();
    }

    public static void load(MinecraftServer server, Executor executor, LevelStorageSource.LevelStorageAccess storage,
                            Map<ResourceKey<Level>, ServerLevel> levels) {
        Path root = server.getWorldPath(LevelResource.ROOT);
        CreativeSettings settings;
        try {
            settings = CreativeSettings.read(root);
        } catch (IOException failure) {
            FasterCreative.LOGGER.error("Could not load the creative dimension settings", failure);
            return;
        }
        DedicatedSettingsCommand.register(server, root);
        if (!settings.enabled()) return;

        var storageData = server.overworld().getDataStorage();
        var factory = new SavedData.Factory<>(() -> new CreativeDimensionData(CreativeSettings.FLAT, settings),
                CreativeDimensionData::load, null);
        try {
            if (levels.containsKey(FLAT_LEVEL)) throw new IllegalStateException("The dimension ID is already in use");
            var generation = CreativeWorldStorage.activeGeneration(root);
            var data = storageData.computeIfAbsent(factory, CreativeWorldStorage.dataName(generation));
            if (!CreativeSettings.FLAT.equals(data.terrain())) throw new IllegalStateException("The fixed creative map must be flat");
            var world = new CreativeWorld(executor, storage, levels);
            if (server.isDedicatedServer()) {
                try {
                    world.owner = CreativeWorldStorage.owner(root);
                } catch (IOException failure) {
                    FasterCreative.LOGGER.error("Could not read the creative dimension owner", failure);
                }
            }
            var dimension = create(server, world, settings, data, generation, false);
            install(server, world, dimension);
        } catch (IOException | RuntimeException failure) {
            FasterCreative.LOGGER.error("Could not load the flat creative dimension {}", FLAT_LEVEL.location(), failure);
        }
    }

    private static CreativeDimension create(MinecraftServer server, CreativeWorld world, CreativeSettings settings,
                                            CreativeDimensionData data, UUID generation, boolean prepareImmediately) {
        var flags = data.createLevelData(settings, true);
        var spawners = List.<net.minecraft.world.level.CustomSpawner>of(
                new net.minecraft.world.level.levelgen.PhantomSpawner(), new net.minecraft.world.level.levelgen.PatrolSpawner(),
                new net.minecraft.world.entity.npc.CatSpawner(), new net.minecraft.world.entity.ai.village.VillageSiege(),
                new net.minecraft.world.entity.npc.WanderingTraderSpawner(flags));
        var storage = (CreativeStorageAccess) world.storage;
        var root = server.getWorldPath(LevelResource.ROOT);
        ServerLevel level = null;
        storage.fasterCreative$constructingDimensionPath(CreativeWorldStorage.generationPath(root, generation));
        try {
            level = new ServerLevel(server, world.executor, world.storage, flags, FLAT_LEVEL, flatDimensionStem(server),
                    PROGRESS, false, BiomeManager.obfuscateSeed(data.seed()), spawners, true, null);
            level.getWorldBorder().applySettings(flags.getWorldBorder());
            level.setSpawnSettings(flags.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL, true);
            if (prepareImmediately) {
                prepareSpawn(level, data);
                level.getChunk(level.getSharedSpawnPos());
            }
            data.capture(level);
            return new CreativeDimension(level, data, generation);
        } catch (RuntimeException failure) {
            if (level != null) close(level);
            throw failure;
        } finally {
            storage.fasterCreative$constructingDimensionPath(null);
        }
    }

    private static void install(MinecraftServer server, CreativeWorld world, CreativeDimension dimension) {
        var root = server.getWorldPath(LevelResource.ROOT);
        ((CreativeStorageAccess) world.storage).fasterCreative$activeDimensionPath(
                CreativeWorldStorage.generationPath(root, dimension.generation()));
        world.active = dimension;
        world.levels.put(FLAT_LEVEL, dimension.level());
        WORLDS.put(server, world);
        try {
            FasterCreative.dimensionLoaded.accept(dimension.level());
        } catch (RuntimeException failure) {
            FasterCreative.LOGGER.error("A mod failed to handle loading the creative dimension", failure);
        }
        FasterCreative.LOGGER.info("Loaded the single flat creative dimension {} (generation {})",
                FLAT_LEVEL.location(), dimension.generation());
    }

    static boolean rebuild(ServerPlayer requester) throws IOException {
        var server = requester.getServer();
        var world = WORLDS.get(server);
        if (world == null || world.rebuilding || world.active.level() != requester.serverLevel() || !canManage(requester)) {
            return false;
        }
        var previous = world.active.level();
        var visitors = List.copyOf(previous.players());
        for (var player : server.getPlayerList().getPlayers()) {
            if (RealmGuard.marked(player) && player.serverLevel() != previous) return false;
        }
        for (var player : visitors) {
            if (!DimensionSessions.canReturnForRebuild(player)) return false;
        }

        var root = server.getWorldPath(LevelResource.ROOT);
        world.rebuilding = true;
        CreativeDimension next = null;
        boolean activated = false;
        try {
            var settings = CreativeSettings.read(root);
            for (var player : visitors) {
                if (DimensionSessions.leaveForRebuild(player) != Result.REQUESTED) return false;
                player.connection.player.sendSystemMessage(Component.translatable("faster_creative.reset_in_progress"));
            }
            if (!previous.players().isEmpty()) return false;
            previous.save(null, true, false);
            if (!previous.players().isEmpty()) return false;

            var generation = UUID.randomUUID();
            var data = new CreativeDimensionData(CreativeSettings.FLAT, settings);
            next = create(server, world, settings, data, generation, true);
            CreativeWorldStorage.activate(root, generation, data, server.registryAccess());
            try {
                FasterCreative.dimensionUnloaded.accept(previous);
            } catch (RuntimeException failure) {
                FasterCreative.LOGGER.error("A mod failed to handle unloading the old creative dimension", failure);
            }
            close(previous);
            server.overworld().getDataStorage().set(CreativeWorldStorage.dataName(generation), data);
            install(server, world, next);
            activated = true;
        } finally {
            if (!activated && next != null) close(next.level());
            world.rebuilding = false;
        }
        for (var visitor : visitors) {
            var player = visitor.connection.player;
            if (WorldSessions.isConnectedPlayer(player)) {
                boolean entered = DimensionSessions.enter(player) == Result.REQUESTED;
                visitor.connection.player.sendSystemMessage(Component.translatable(
                        entered ? "faster_creative.reset_done" : "faster_creative.reset_reenter"));
            }
        }
        return true;
    }

    private static void close(ServerLevel level) {
        try {
            level.close();
        } catch (IOException | RuntimeException failure) {
            FasterCreative.LOGGER.error("Could not close the old creative level storage", failure);
        }
    }

    public static boolean canRescueFromVoid(ServerPlayer player) {
        return player.isAlive() && WorldSessions.isConnectedPlayer(player) && managed(player.serverLevel())
                && RealmGuard.marked(player) && !RealmGuard.quarantined(player);
    }

    public static void rescueFromVoid(ServerPlayer player) {
        var level = player.serverLevel();
        prepareSpawn(level);
        var spawn = level.getSharedSpawnPos();
        level.getChunk(spawn);
        var body = player.getDimensions(Pose.STANDING).makeBoundingBox(spawn.getBottomCenter());
        if (!level.noCollision(player, body) || level.noCollision(player, body.move(0, -1, 0))) {
            spawn = player.adjustSpawnLocation(level, spawn);
        }
        var position = spawn.getBottomCenter();
        if (player.teleportTo(level, position.x, position.y, position.z, Set.of(), level.getSharedSpawnAngle(), 0)) {
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
        }
    }

    static LevelStem flatDimensionStem(MinecraftServer server) {
        var registry = server.registryAccess();
        var biome = registry.registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS);
        var flat = new FlatLevelGeneratorSettings(java.util.Optional.of(HolderSet.direct(List.of())), biome, List.of());
        flat.getLayersInfo().addAll(flatLayers());
        flat.updateLayers();
        return new LevelStem(registry.registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(BuiltinDimensionTypes.OVERWORLD),
                new FlatLevelSource(flat));
    }

    static List<FlatLayerInfo> flatLayers() {
        // Bottom to top at Y=-64, -63..-1, 0..58, 59..62 and 63.
        return List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(63, Blocks.DEEPSLATE),
                new FlatLayerInfo(59, Blocks.STONE), new FlatLayerInfo(4, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK));
    }

    static void prepareSpawn(ServerLevel level) {
        prepareSpawn(level, WORLDS.get(level.getServer()).active.data());
    }

    private static void prepareSpawn(ServerLevel level, CreativeDimensionData data) {
        var flags = (net.minecraft.world.level.storage.PrimaryLevelData) level.getLevelData();
        if (!flags.isInitialized()) {
            if (portalDimension(level) == Level.END) {
                var landing = ServerLevel.END_SPAWN_POINT.below();
                EndPlatformFeature.createEndPlatform(level, landing, false);
                flags.setSpawn(landing, net.minecraft.core.Direction.WEST.toYRot());
            } else {
                dev.fastercreative.mixin.WorldSpawnAccess.fasterCreative$setInitialSpawn(level, flags, data.bonusChest(), false);
            }
            flags.setInitialized(true);
            data.capture(level);
        }
    }

    public static void beforeSave(MinecraftServer server) {
        var world = WORLDS.get(server);
        if (world != null) world.active.data().capture(world.active.level());
    }

    public static void stopped(MinecraftServer server) {
        WORLDS.remove(server);
    }
}
