package dev.fastercreative.mixin;

import dev.fastercreative.GeneratedRegions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({AbstractPiglin.class, Hoglin.class})
abstract class RegionPiglinMixin {
    @Redirect(method = "isConverting", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;piglinSafe()Z"))
    private boolean fasterCreative$regionalZombification(DimensionType type) {
        var mob = (LivingEntity) (Object) this;
        return GeneratedRegions.dimensionAt(mob.level(), mob.blockPosition()).piglinSafe();
    }
}
