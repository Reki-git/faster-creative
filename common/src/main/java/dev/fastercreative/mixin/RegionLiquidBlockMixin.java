package dev.fastercreative.mixin;

import dev.fastercreative.GeneratedRegions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LiquidBlock.class)
abstract class RegionLiquidBlockMixin {
    @Redirect(method = {"onPlace", "neighborChanged"}, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/material/FlowingFluid;getTickDelay(Lnet/minecraft/world/level/LevelReader;)I"))
    private int fasterCreative$regionalFirstLavaTick(FlowingFluid fluid, LevelReader reader, BlockState state, Level level, BlockPos pos) {
        return GeneratedRegions.fluidDelay(fluid, level, pos);
    }

    @Redirect(method = "updateShape", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/material/FlowingFluid;getTickDelay(Lnet/minecraft/world/level/LevelReader;)I"))
    private int fasterCreative$regionalLavaNeighborTick(FlowingFluid fluid, LevelReader reader, BlockState state,
            Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos) {
        return GeneratedRegions.fluidDelay(fluid, level, pos);
    }
}
