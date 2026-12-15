package dev.fastercreative.mixin;

import dev.fastercreative.GeneratedRegions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FlowingFluid.class)
abstract class RegionFluidMixin {
    @Shadow protected abstract int getDropOff(LevelReader level);
    @Shadow protected abstract int getSlopeFindDistance(LevelReader level);

    @Redirect(method = {"getNewLiquid", "spreadToSides"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/material/FlowingFluid;getDropOff(Lnet/minecraft/world/level/LevelReader;)I"))
    private int fasterCreative$regionalLavaDecay(FlowingFluid fluid, LevelReader reader, Level level, BlockPos pos) {
        if (!(fluid instanceof LavaFluid)) return getDropOff(reader);
        var type = GeneratedRegions.dimensionAt(level, pos);
        return type == level.dimensionType() ? getDropOff(reader) : type.ultraWarm() ? 1 : 2;
    }

    @Redirect(method = "getSlopeDistance", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/material/FlowingFluid;getSlopeFindDistance(Lnet/minecraft/world/level/LevelReader;)I"))
    private int fasterCreative$regionalLavaSlope(FlowingFluid fluid, LevelReader reader, LevelReader level, BlockPos pos) {
        if (!(fluid instanceof LavaFluid)) return getSlopeFindDistance(reader);
        var type = GeneratedRegions.dimensionAt(level, pos);
        return type == level.dimensionType() ? getSlopeFindDistance(reader) : type.ultraWarm() ? 4 : 2;
    }
}
