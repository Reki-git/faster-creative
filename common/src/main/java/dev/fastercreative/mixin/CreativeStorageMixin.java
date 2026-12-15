package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.CreativeStorageAccess;
import java.nio.file.Path;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelStorageSource.LevelStorageAccess.class)
abstract class CreativeStorageMixin implements CreativeStorageAccess {
    @Unique private volatile Path fasterCreative$activeDimensionPath;
    @Unique private final ThreadLocal<Path> fasterCreative$constructingDimensionPath = new ThreadLocal<>();

    @Override
    public void fasterCreative$activeDimensionPath(Path path) {
        fasterCreative$activeDimensionPath = path;
    }

    @Override
    public void fasterCreative$constructingDimensionPath(Path path) {
        if (path == null) fasterCreative$constructingDimensionPath.remove();
        else fasterCreative$constructingDimensionPath.set(path);
    }

    @Inject(method = "getDimensionPath", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$versionedStorage(ResourceKey<Level> key, CallbackInfoReturnable<Path> callback) {
        if (!CreativeDimensions.FLAT_LEVEL.equals(key)) return;
        var path = fasterCreative$constructingDimensionPath.get();
        if (path == null) path = fasterCreative$activeDimensionPath;
        if (path != null) callback.setReturnValue(path);
    }
}
