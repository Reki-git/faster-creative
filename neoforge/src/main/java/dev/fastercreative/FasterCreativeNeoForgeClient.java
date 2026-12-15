package dev.fastercreative;

import dev.fastercreative.client.GeneratorOutline;
import net.minecraft.world.level.GrassColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = FasterCreative.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FasterCreativeNeoForgeClient {
    private FasterCreativeNeoForgeClient() {}

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, index) -> GrassColor.get(0.5D, 1.0D), FasterCreative.saveItem.get());
    }

    @EventBusSubscriber(modid = FasterCreative.MOD_ID, value = Dist.CLIENT)
    public static final class PreviewRenderer {
        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                GeneratorOutline.render(event.getPoseStack(), event.getCamera());
            }
        }
    }
}
