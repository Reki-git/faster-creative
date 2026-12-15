package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.FasterCreative;
import java.util.Map;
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
@Mixin(targets = "net.irisshaders.iris.shaderpack.ShaderPack", remap = false)
abstract class IrisDimensionMixin {
    @Unique private boolean fasterCreative$shaderLookupUnavailable;

    @Inject(method = "getProgramSet", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void fasterCreative$copyOriginalShaderMapping(@Coerce Object dimension, CallbackInfoReturnable<Object> callback) {
        if (dimension == null || fasterCreative$shaderLookupUnavailable) return;
        var id = ResourceLocation.tryParse(dimension.toString());
        if (id == null || !id.getNamespace().equals(FasterCreative.MOD_ID) || !id.getPath().startsWith("creative/")) return;
        var original = CreativeDimensions.copiedDimension(id);
        if (original == null) {
            var level = Minecraft.getInstance().level;
            if (level == null || !level.dimension().location().equals(id)) return;
            original = level.dimensionType().effectsLocation();
        }
        try {
            @SuppressWarnings("unchecked")
            var overrides = (Map<Object, String>) getClass().getMethod("getDimensionMap").invoke(this);
            if (overrides.containsKey(dimension)) return;
            var canonical = dimension.getClass().getConstructor(String.class).newInstance(original.toString());
            if (!overrides.containsKey(canonical)) return;
            // Changing dimensionMap also changes Iris's pipeline identity during a world transition.
            // Resolve the original program set without modifying the shader pack's dimension mappings.
            var programs = getClass().getMethod("getProgramSet", dimension.getClass()).invoke(this, canonical);
            callback.setReturnValue(programs);
        } catch (ReflectiveOperationException | UnsupportedOperationException failure) {
            fasterCreative$shaderLookupUnavailable = true;
            FasterCreative.LOGGER.warn("Could not apply the original dimension's Iris shader mapping", failure);
        }
    }
}
