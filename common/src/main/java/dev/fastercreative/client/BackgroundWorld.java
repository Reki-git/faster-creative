package dev.fastercreative.client;

import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import com.mojang.serialization.Dynamic;
import dev.fastercreative.ChildProcess;
import dev.fastercreative.CreativeSettings;
import dev.fastercreative.FasterCreative;
import dev.fastercreative.StartupProgress;
import java.io.IOException;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.WorldStem;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.validation.ContentValidationException;

public final class BackgroundWorld {
    private static boolean preloaded;
    private static boolean loading;
    private static int pollingTicks;

    private BackgroundWorld() {}

    public static boolean preloaded() {
        return preloaded;
    }

    public static void tick(Minecraft client) {
        var server = client.getSingleplayerServer();
        if (server != null) {
            if (server.isShutdown()) client.stop();
            return;
        }
        if (ChildProcess.stopRequested()) {
            client.stop();
            return;
        }
        if (loading || !client.isGameLoadFinished() || client.getOverlay() != null) return;
        if (!preloaded) {
            preloaded = true;
            ChildProcess.reportProgress(StartupProgress.PRELOADED);
            FasterCreative.LOGGER.info("Creative background resources are ready");
        }
        if (++pollingTicks % 5 != 0 || !ChildProcess.worldRequested()) return;
        loading = true;
        try {
            load(client);
        } catch (Exception failure) {
            FasterCreative.LOGGER.error("The background client could not load the creative sub-save", failure);
            client.stop();
        }
    }

    private static void load(Minecraft client) throws IOException, ContentValidationException {
        ChildProcess.reportProgress(StartupProgress.DATA_PACKS);
        var world = ChildProcess.worldDirectory();
        var source = LevelStorageSource.createDefault(world.getParent());
        var storage = source.validateAndCreateAccess(CreativeSettings.CHILD);
        WorldStem stem = null;
        boolean handedOff = false;
        try {
            var settings = ChildProcess.settings();
            var packs = ServerPacksSource.createPackRepository(storage);
            Dynamic<?> saved = storage.hasWorldData() ? storage.getDataTag() : null;
            if (saved != null) FasterCreative.readChildSaveMetadata.accept(storage);
            var config = new WorldLoader.InitConfig(ChildProcess.configuredPacks(packs, false), Commands.CommandSelection.INTEGRATED, 2);
            var data = WorldLoader.load(config, context -> {
                var dimensions = context.datapackDimensions().registryOrThrow(Registries.LEVEL_STEM);
                if (saved != null) {
                    var existing = LevelStorageSource.getLevelDataAndDimensions(saved, context.dataConfiguration(),
                            dimensions, context.datapackWorldgen());
                    return new WorldLoader.DataLoadOutput<>(existing.worldData(), existing.dimensions().dimensionsRegistryAccess());
                }
                var preset = ResourceKey.create(Registries.WORLD_PRESET, ResourceLocation.parse(settings.preset()));
                WorldPreset generator = context.datapackWorldgen().registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(preset).value();
                var complete = generator.createWorldDimensions().bake(dimensions);
                var rules = new GameRules(new Dynamic<>(NbtOps.INSTANCE, settings.rules()));
                var level = new LevelSettings("Creative", GameType.CREATIVE, false, settings.difficulty(), true,
                        rules, context.dataConfiguration());
                var options = new WorldOptions(WorldOptions.parseSeed(settings.seed()).orElseGet(WorldOptions::randomSeed),
                        settings.structures(), settings.bonusChest());
                var created = new PrimaryLevelData(level, options, complete.specialWorldProperty(), complete.lifecycle());
                return new WorldLoader.DataLoadOutput<>(created, complete.dimensionsRegistryAccess());
            }, WorldStem::new, Util.backgroundExecutor(), client);
            client.managedBlock(data::isDone);
            stem = data.join();
            if (ChildProcess.stopRequested()) {
                client.stop();
                return;
            }
            storage.saveDataTag(stem.registries().compositeAccess(), stem.worldData());
            var authentication = new YggdrasilAuthenticationService(client.getProxy());
            var services = Services.create(authentication, client.gameDirectory);
            services.profileCache().setExecutor(client);
            SkullBlockEntity.setup(services, client);
            GameProfileCache.setUsesAuthentication(false);
            WorldStem openedStem = stem;
            IntegratedServer server = MinecraftServer.spin(thread -> new IntegratedServer(thread, client,
                    storage, packs, openedStem, services, LoggerChunkProgressListener::create));
            handedOff = true;
            ((ClientBridge) client).fasterCreative$attach(server);
        } finally {
            if (!handedOff) {
                if (stem != null) stem.close();
                storage.safeClose();
            }
        }
    }
}
