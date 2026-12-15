package dev.fastercreative;

import dev.fastercreative.client.ClientSessions;
import dev.fastercreative.client.CreativeFeatureUi;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(FasterCreative.MOD_ID)
public final class FasterCreativeNeoForge {
    public FasterCreativeNeoForge(IEventBus events) {
        ChildProcess.reportProgress(StartupProgress.MODS);
        FasterCreative.childManifest = "META-INF/neoforge.mods.toml";
        FasterCreative.readChildSaveMetadata = storage -> storage.readAdditionalLevelSaveData(false);
        FasterCreative.clientEntrypoint = () -> {
            var versions = FMLLoader.versionInfo();
            return List.of("cpw.mods.bootstraplauncher.BootstrapLauncher", "--launchTarget", "forgeclient",
                    "--fml.neoForgeVersion", versions.neoForgeVersion(), "--fml.fmlVersion", versions.fmlVersion(),
                    "--fml.mcVersion", versions.mcVersion(), "--fml.neoFormVersion", versions.neoFormVersion());
        };
        FasterCreative.childLauncher = directory -> {
            String version = ModList.get().getModContainerById("neoforge").orElseThrow().getModInfo().getVersion().toString();
            String platform = java.io.File.separatorChar == '\\' ? "win_args.txt" : "unix_args.txt";
            var arguments = directory.resolve("libraries/net/neoforged/neoforge").resolve(version).resolve(platform);
            if (!Files.isRegularFile(arguments)) throw new IOException("Missing NeoForge server arguments: " + arguments);
            return List.of("@" + arguments);
        };
        DeferredRegister.Items items = DeferredRegister.createItems(FasterCreative.MOD_ID);
        FasterCreative.saveItem = items.<Item>register("creative_save", CreativeSaveItem::new);
        FasterCreative.structureItem = items.<Item>register("structure_builder", StructureBuilderItem::new);
        FasterCreative.biomeGeneratorItem = items.<Item>register("biome_generator", GeneratorItem::new);
        // Preserve the item ID in old inventories. Its only action is now structure placement.
        items.<Item>register("dimension_generator", StructureBuilderItem::new);
        items.register(events);
        FasterCreative.serverSender = PacketDistributor::sendToPlayer;
        FasterCreative.featureSender = PacketDistributor::sendToPlayer;
        FasterCreative.clientSupportsSwitch = player -> NetworkRegistry.hasChannel(player.connection,
                ControlPacket.ToClient.TYPE.id());
        FasterCreative.anvilWear = CommonHooks::onAnvilRepair;
        FasterCreative.playerSaved = net.neoforged.neoforge.event.EventHooks::firePlayerSavingEvent;
        events.addListener(this::registerPackets);
        events.addListener(this::addToCreativeTab);
        FasterCreative.dimensionLoaded = level -> {
            level.getServer().markWorldsDirty();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                    new net.neoforged.neoforge.event.level.LevelEvent.Load(level));
        };
        FasterCreative.dimensionUnloaded = level -> net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
        FasterCreative.roleChanged = (player, origin) -> {
            net.neoforged.neoforge.attachment.AttachmentSync.syncInitialPlayerAttachments(player);
            net.neoforged.neoforge.event.EventHooks.firePlayerChangedDimensionEvent(player, origin.dimension(),
                    player.serverLevel().dimension());
        };
    }

    private void registerPackets(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("4");
        registrar.playToServer(ControlPacket.ToServer.TYPE, ControlPacket.ToServer.CODEC,
                (packet, context) -> {
                    if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                        WorldSessions.handle(player, packet);
                    }
                });
        registrar.playToClient(ControlPacket.ToClient.TYPE, ControlPacket.ToClient.CODEC,
                (packet, context) -> ClientSessions.receive(packet));
        registrar.playToServer(FeaturePacket.ToServer.TYPE, FeaturePacket.ToServer.CODEC,
                (packet, context) -> { if (context.player() instanceof net.minecraft.server.level.ServerPlayer player)
                    CreativeFeatures.handle(player, packet); });
        registrar.playToClient(FeaturePacket.ToClient.TYPE, FeaturePacket.ToClient.CODEC,
                (packet, context) -> CreativeFeatureUi.receive(packet));
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
            event.accept(FasterCreative.saveItem.get());
            event.accept(FasterCreative.structureItem.get());
            event.accept(FasterCreative.biomeGeneratorItem.get());
        }
    }
}
