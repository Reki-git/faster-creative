package dev.fastercreative.mixin;

import dev.fastercreative.GeneratedRegions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(BucketItem.class)
abstract class RegionBucketMixin {
    @Redirect(method = "emptyContents*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;ultraWarm()Z"))
    private boolean fasterCreative$regionalBucket(DimensionType type, Player player, Level level, BlockPos pos) {
        return GeneratedRegions.dimensionAt(level, pos).ultraWarm();
    }
}
