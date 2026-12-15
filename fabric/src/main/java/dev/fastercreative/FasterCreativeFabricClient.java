package dev.fastercreative;

import dev.fastercreative.client.ClientSessions;
import dev.fastercreative.client.CreativeFeatureUi;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.level.GrassColor;

public final class FasterCreativeFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ColorProviderRegistry.ITEM.register((stack, index) -> GrassColor.get(0.5D, 1.0D), FasterCreative.saveItem.get());
        ClientPlayNetworking.registerGlobalReceiver(ControlPacket.ToClient.TYPE,
                (packet, context) -> ClientSessions.receive(packet));
        ClientPlayNetworking.registerGlobalReceiver(FeaturePacket.ToClient.TYPE,
                (packet, context) -> CreativeFeatureUi.receive(packet));
    }
}
