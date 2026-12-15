package dev.fastercreative.mixin;

import dev.fastercreative.GeneratedRegions;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Monster.class)
abstract class RegionMonsterMixin {
    @Inject(method = "isDarkEnoughToSpawn", at = @At("HEAD"), cancellable = true)
    private static void fasterCreative$regionalSpawnLight(ServerLevelAccessor level, BlockPos pos, RandomSource random,
                                                          CallbackInfoReturnable<Boolean> callback) {
        var type = GeneratedRegions.dimensionAt(level.getLevel(), pos);
        if (type == level.dimensionType()) return;
        if (type.hasSkyLight() && level.getBrightness(LightLayer.SKY, pos) > random.nextInt(32)) {
            callback.setReturnValue(false);
            return;
        }
        int block = level.getBrightness(LightLayer.BLOCK, pos);
        int raw = type.hasSkyLight() ? level.getMaxLocalRawBrightness(pos) : block;
        callback.setReturnValue((type.monsterSpawnBlockLightLimit() >= 15 || block <= type.monsterSpawnBlockLightLimit())
                && raw <= type.monsterSpawnLightTest().sample(random));
    }
}
