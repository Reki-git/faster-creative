package dev.fastercreative;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;

public final class FasterCreativeFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ChildProcess.reportProgress(StartupProgress.MODS);
        FasterCreative.childManifest = "fabric.mod.json";
        FasterCreative.clientEntrypoint = () -> List.of("net.fabricmc.loader.impl.launch.knot.KnotClient");
        FasterCreative.childLauncher = directory -> {
            var launcher = directory.resolve("fabric-server-launch.jar");
            if (!Files.isRegularFile(launcher)) throw new IOException("Missing Fabric server launcher: " + launcher);
            return List.of("-jar", launcher.toString());
        };
        var save = Registry.register(BuiltInRegistries.ITEM, FasterCreative.id("creative_save"), new CreativeSaveItem());
        FasterCreative.saveItem = () -> save;
        var structure = Registry.register(BuiltInRegistries.ITEM, FasterCreative.id("structure_builder"), new StructureBuilderItem());
        FasterCreative.structureItem = () -> structure;
        var biomeGenerator = Registry.register(BuiltInRegistries.ITEM, FasterCreative.id("biome_generator"), new GeneratorItem());
        // Preserve the item ID in old inventories. Its only action is now structure placement.
        Registry.register(BuiltInRegistries.ITEM, FasterCreative.id("dimension_generator"), new StructureBuilderItem());
        FasterCreative.biomeGeneratorItem = () -> biomeGenerator;
        FasterCreative.serverSender = ServerPlayNetworking::send;
        FasterCreative.featureSender = ServerPlayNetworking::send;
        FasterCreative.clientSupportsSwitch = player -> ServerPlayNetworking.canSend(player, ControlPacket.ToClient.TYPE);
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(save));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(structure));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.accept(biomeGenerator));
        PayloadTypeRegistry.playC2S().register(ControlPacket.ToServer.TYPE, ControlPacket.ToServer.CODEC);
        PayloadTypeRegistry.playS2C().register(ControlPacket.ToClient.TYPE, ControlPacket.ToClient.CODEC);
        PayloadTypeRegistry.playC2S().register(FeaturePacket.ToServer.TYPE, FeaturePacket.ToServer.CODEC);
        PayloadTypeRegistry.playS2C().register(FeaturePacket.ToClient.TYPE, FeaturePacket.ToClient.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ControlPacket.ToServer.TYPE,
                (packet, context) -> WorldSessions.handle(context.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(FeaturePacket.ToServer.TYPE,
                (packet, context) -> context.server().execute(() -> CreativeFeatures.handle(context.player(), packet)));
        FasterCreative.dimensionLoaded = level -> net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents.LOAD
                .invoker().onWorldLoad(level.getServer(), level);
        FasterCreative.dimensionUnloaded = level -> net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents.UNLOAD
                .invoker().onWorldUnload(level.getServer(), level);
        FasterCreative.roleChanged = (player, origin) -> net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents
                .AFTER_PLAYER_CHANGE_WORLD.invoker().afterChangeWorld(player, origin, player.serverLevel());
    }
}
