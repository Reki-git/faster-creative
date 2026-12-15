package dev.fastercreative.mixin;

import dev.fastercreative.CreativeDimensions;
import dev.fastercreative.GeneratedRegions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = NaturalSpawner.class, priority = 300)
abstract class RegionSpawnMixin {
    // Spawn optimizers may replace the lookup. Adjust its result once it has been stored.
    @ModifyVariable(method = "getRandomSpawnMobAt", at = @At("STORE"), ordinal = 0)
    private static Holder<Biome> fasterCreative$spawnBiome(Holder<Biome> biome, ServerLevel level,
            StructureManager structures, ChunkGenerator generator, MobCategory group, RandomSource random, BlockPos pos) {
        return GeneratedRegions.spawnBiome(level, pos, biome);
    }

    @ModifyVariable(method = "mobsAt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static Holder<Biome> fasterCreative$regionalSpawns(Holder<Biome> biome, ServerLevel level,
            StructureManager structures, ChunkGenerator generator, MobCategory group, BlockPos pos) {
        return GeneratedRegions.spawnBiome(level, pos, biome);
    }

    @Inject(method = "mobsAt", at = @At("HEAD"), cancellable = true)
    private static void fasterCreative$skipIncompleteRegions(ServerLevel level, StructureManager structures,
            ChunkGenerator generator, MobCategory group, BlockPos pos, Holder<Biome> biome,
            CallbackInfoReturnable<WeightedRandomList<MobSpawnSettings.SpawnerData>> callback) {
        if (GeneratedRegions.generating(level, new ChunkPos(pos))) callback.setReturnValue(WeightedRandomList.create());
    }

    @Inject(method = "getRoughBiome", at = @At("RETURN"), cancellable = true)
    private static void fasterCreative$regionalSpawnCosts(BlockPos pos, ChunkAccess chunk, CallbackInfoReturnable<Biome> callback) {
        if (chunk instanceof LevelChunk full && full.getLevel() instanceof ServerLevel level
                && CreativeDimensions.managed(level)) {
            var regional = GeneratedRegions.spawnBiome(level, pos, null);
            if (regional != null) callback.setReturnValue(regional.value());
        }
    }
}
