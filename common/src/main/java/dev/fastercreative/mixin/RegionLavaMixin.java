package dev.fastercreative.mixin;

import dev.fastercreative.GeneratedRegions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LavaFluid.class)
abstract class RegionLavaMixin {
    @Redirect(method = "getSpreadDelay", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/material/LavaFluid;getTickDelay(Lnet/minecraft/world/level/LevelReader;)I"))
    private int fasterCreative$regionalLavaDelay(LavaFluid fluid, LevelReader reader, Level level, BlockPos pos) {
        return GeneratedRegions.fluidDelay(fluid, level, pos);
    }
}
