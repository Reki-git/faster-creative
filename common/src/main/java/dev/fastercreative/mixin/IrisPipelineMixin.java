package dev.fastercreative.mixin;

import dev.fastercreative.FasterCreative;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.PipelineManager", remap = false)
abstract class IrisPipelineMixin {
    @Unique private boolean fasterCreative$pipelineLookupUnavailable;

    @Inject(method = "preparePipeline", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void fasterCreative$reuseActiveDimensionPipeline(@Coerce Object dimension, CallbackInfoReturnable<Object> callback) {
        if (dimension == null || fasterCreative$pipelineLookupUnavailable) return;
        var id = ResourceLocation.tryParse(dimension.toString());
        if (id == null || !id.getNamespace().equals(FasterCreative.MOD_ID) || !id.getPath().startsWith("creative/")) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(id)) return;
        try {
            // Iris uses the dimension's effects as its fallback identity for End/Nether shaders.
            // Colorwheel requests the actual level ID, which otherwise allocates a second pipeline.
            // Ask Iris for its current identity so explicit shader-pack mappings still take priority.
            var iris = Class.forName("net.irisshaders.iris.Iris");
            var active = iris.getMethod("getCurrentDimension").invoke(null);
            if (active == null || active.equals(dimension)) return;
            var pipeline = getClass().getMethod("preparePipeline", dimension.getClass()).invoke(this, active);
            callback.setReturnValue(pipeline);
        } catch (ReflectiveOperationException failure) {
            fasterCreative$pipelineLookupUnavailable = true;
            FasterCreative.LOGGER.warn("Could not reuse Iris's active dimension pipeline", failure);
        }
    }
}
