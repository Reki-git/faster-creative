package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
abstract class NeoForgeWorldMapMixin {
    @Inject(method = "forgeGetWorldMap", at = @At("RETURN"), cancellable = true, remap = false)
    private void fasterCreative$hideCreativeWorldMap(CallbackInfoReturnable<Map<ResourceKey<Level>, ServerLevel>> callback) {
        var worlds = callback.getReturnValue();
        if (worlds.keySet().stream().noneMatch(CreativeDimensions::isCreative)) return;
        var visible = new LinkedHashMap<ResourceKey<Level>, ServerLevel>();
        worlds.forEach((key, level) -> {
            if (!CreativeDimensions.isCreative(key)) visible.put(key, level);
        });
        callback.setReturnValue(java.util.Collections.unmodifiableMap(visible));
    }
}
