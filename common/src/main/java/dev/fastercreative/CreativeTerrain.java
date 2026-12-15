package dev.fastercreative;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

public final class CreativeTerrain {
    private static final int BLOCKS_PER_TICK = 1024;
    static final net.minecraft.server.level.TicketType<ChunkPos> TICKET = net.minecraft.server.level.TicketType.create(
            "faster_creative_generation", java.util.Comparator.comparingLong(ChunkPos::toLong), 40);
    private record Sample(ChunkAccess chunk, boolean decorated) {}

    static final class Job {
        final ChunkPos chunk;
        final GeneratedRegions.Request request;
        final CompletableFuture<Sample> plan;
        final GenerationRange clip;
        int next;

        Job(ChunkPos chunk, GeneratedRegions.Request request, CompletableFuture<Sample> plan) {
            this.chunk = chunk;
            this.request = request;
            this.plan = plan;
            clip = request.range() == null ? new GenerationRange(chunk.getMinBlockX(), chunk.getMinBlockZ(),
                    chunk.getMaxBlockX(), chunk.getMaxBlockZ()) : request.range().clippedTo(chunk);
        }
    }

    private CreativeTerrain() {}

    static boolean supported(ServerLevel source, boolean biome) {
        if (source == null) return false;
        var generator = source.getChunkSource().getGenerator();
        return generator instanceof NoiseBasedChunkGenerator || !biome && generator instanceof FlatLevelSource;
    }

    private static CompletableFuture<Sample> sample(ServerLevel target, ChunkPos pos, GeneratedRegions.Profile profile) {
        var source = GeneratedRegions.source(target, profile.dimension());
        if (!supported(source, profile.biome() != null)) throw new IllegalArgumentException("Unsupported source generator");
        var biomes = target.registryAccess().registryOrThrow(Registries.BIOME);
        var sourceGenerator = source.getChunkSource().getGenerator();
        var biome = profile.biome() == null ? null : biomes.getHolder(profile.biome()).orElseThrow();
        ChunkGenerator terrain = biome == null ? sourceGenerator
                : new NoiseBasedChunkGenerator(new FixedBiomeSource(biome),
                        ((NoiseBasedChunkGenerator) sourceGenerator).generatorSettings());
        var random = source.getChunkSource().randomState();
        long seed = source.getSeed();
        var structures = new StructureManager(target, new WorldOptions(seed, false, false), null) {
            @Override public List<StructureStart> startsForStructure(ChunkPos chunk, Predicate<Structure> predicate) {
                return List.of();
            }
        };
        // Source and destination coordinates share a single noise field. A per-chunk biome search breaks seams.
        var neighbors = new LinkedHashMap<Long, CompletableFuture<ChunkAccess>>();
        ChunkPos.rangeClosed(pos, 1).forEach(chunk -> neighbors.put(chunk.toLong(),
                sampleChunk(chunk, terrain, random, structures, source, biomes, seed)));
        return CompletableFuture.allOf(neighbors.values().toArray(CompletableFuture[]::new)).thenComposeAsync(ignored -> {
            var sampled = neighbors.get(pos.toLong()).join();
            try {
                Heightmap.primeHeightmaps(sampled, ChunkStatus.FEATURES.heightmapsAfter());
                var region = new ScratchRegion(target, source, terrain, sampled, neighbors);
                terrain.applyBiomeDecoration(region, sampled, structures);
                return CompletableFuture.completedFuture(new Sample(sampled, true));
            } catch (RuntimeException failure) {
                FasterCreative.LOGGER.warn("Could not decorate creative terrain sampled at {}, using its surface only", pos, failure);
                return sampleChunk(pos, terrain, random, structures, source, biomes, seed)
                        .thenApply(chunk -> new Sample(chunk, false));
            }
        }, Util.backgroundExecutor());
    }

    static CompletableFuture<ChunkAccess> sampleChunk(ChunkPos pos, ChunkGenerator terrain, RandomState random,
            StructureManager structures, LevelHeightAccessor height, Registry<Biome> biomes, long seed) {
        var scratch = new ProtoChunk(pos, UpgradeData.EMPTY, height, biomes, null);
        var blender = Blender.empty();
        return terrain.createBiomes(random, blender, structures, scratch)
                .thenCompose(chunk -> {
                    scratch.setPersistedStatus(ChunkStatus.BIOMES);
                    return terrain.fillFromNoise(blender, random, structures, chunk);
                })
                .thenApplyAsync(chunk -> {
                    scratch.setPersistedStatus(ChunkStatus.NOISE);
                    if (terrain instanceof NoiseBasedChunkGenerator noise) {
                        var biomeManager = new BiomeManager((x, y, z) -> (QuartPos.toBlock(x) >> 4) == pos.x
                                && (QuartPos.toBlock(z) >> 4) == pos.z ? chunk.getNoiseBiome(x, y, z)
                                        : terrain.getBiomeSource().getNoiseBiome(x, y, z, random.sampler()),
                                BiomeManager.obfuscateSeed(seed));
                        noise.buildSurface(chunk, new WorldGenerationContext(noise, chunk), random, structures,
                                biomeManager, biomes, blender);
                    }
                    scratch.setPersistedStatus(ChunkStatus.CARVERS);
                    return chunk;
                }, Util.backgroundExecutor());
    }

    /** Decoration uses a small set of temporary neighbor chunks and writes only to those chunks. */
    private static final class ScratchRegion extends WorldGenRegion {
        private static final net.minecraft.world.level.chunk.status.ChunkStep FEATURES =
                ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES);
        private final ServerLevel source;
        private final ChunkGenerator generator;
        private final BiomeManager biomes;
        private final RandomSource random;

        ScratchRegion(ServerLevel target, ServerLevel source, ChunkGenerator generator, ChunkAccess center,
                      Map<Long, CompletableFuture<ChunkAccess>> neighbors) {
            super(target, cache(source, center, neighbors), FEATURES, center);
            this.source = source;
            this.generator = generator;
            biomes = new BiomeManager(this, BiomeManager.obfuscateSeed(source.getSeed()));
            random = RandomSource.create(source.getSeed() ^ center.getPos().toLong());
        }

        private static StaticCache2D<GenerationChunkHolder> cache(ServerLevel source, ChunkAccess center,
                                                                Map<Long, CompletableFuture<ChunkAccess>> neighbors) {
            var biomes = source.registryAccess().registryOrThrow(Registries.BIOME);
            return StaticCache2D.create(center.getPos().x, center.getPos().z, FEATURES.directDependencies().size() - 1,
                    (x, z) -> new GenerationChunkHolder(new ChunkPos(x, z)) {
                        private ChunkAccess chunk;
                        @Override public int getTicketLevel() { return 0; }
                        @Override public int getQueueLevel() { return 0; }
                        @Override public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
                            if (chunk == null) {
                                var sample = neighbors.get(getPos().toLong());
                                chunk = sample == null ? new ProtoChunk(getPos(), UpgradeData.EMPTY, source, biomes, null)
                                        : sample.join();
                            }
                            return chunk;
                        }
                    });
        }

        @Override public long getSeed() { return source.getSeed(); }
        @Override public int getSeaLevel() { return source.getSeaLevel(); }
        @Override public int getMinBuildHeight() { return source.getMinBuildHeight(); }
        @Override public int getHeight() { return source.getHeight(); }
        @Override public BiomeManager getBiomeManager() { return biomes; }
        @Override public RandomSource getRandom() { return random; }
        @Override public net.minecraft.world.level.dimension.DimensionType dimensionType() { return source.dimensionType(); }
        @Override public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
            return generator.getBiomeSource().getNoiseBiome(x, y, z, source.getChunkSource().randomState().sampler());
        }

        @Override
        public boolean setBlock(BlockPos pos, BlockState state, int flags, int recursion) {
            if (!ensureCanWrite(pos) || isOutsideBuildHeight(pos)) return false;
            var chunk = getChunk(pos);
            var old = chunk.setBlockState(pos, state, false);
            if (old != null && old.getBlock() != state.getBlock()) {
                if (state.getBlock() instanceof EntityBlock entityBlock) {
                    var blockEntity = entityBlock.newBlockEntity(pos, state);
                    if (blockEntity != null) chunk.setBlockEntity(blockEntity);
                } else if (old.hasBlockEntity()) {
                    chunk.removeBlockEntity(pos);
                }
            }
            return true;
        }
    }

    public static void tick(ServerLevel level) {
        var state = GeneratedRegions.get(level);
        if (state.running == null) {
            for (var entry : state.requests.entrySet()) {
                var pos = new ChunkPos(entry.getKey());
                hold(level, pos);
                if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null) return;
                try {
                    var request = entry.getValue();
                    state.running = new Job(pos, request, sample(level, pos, request.profile()));
                } catch (RuntimeException failure) {
                    fail(level, state, pos, entry.getValue(), failure);
                }
                break;
            }
        }
        var job = state.running;
        if (job == null) return;
        hold(level, job.chunk);
        if (!job.plan.isDone()) return;
        try {
            apply(level, state, job, job.plan.join());
        } catch (RuntimeException failure) {
            fail(level, state, job.chunk, job.request, failure);
        }
    }

    private static void apply(ServerLevel level, GeneratedRegions state, Job job, Sample sample) {
        var plan = sample.chunk();
        var destination = level.getChunkSource().getChunkNow(job.chunk.x, job.chunk.z);
        if (destination == null) return;
        var pos = new BlockPos.MutableBlockPos();
        int width = job.clip.maxX() - job.clip.minX() + 1;
        int columns = width * (job.clip.maxZ() - job.clip.minZ() + 1);
        int size = level.getHeight() * columns;
        int end = Math.min(size, job.next + BLOCKS_PER_TICK);
        var range = job.request.range();
        while (job.next < end) {
            int index = job.next++;
            pos.set(job.clip.minX() + index % width, level.getMinBuildHeight() + index / columns,
                    job.clip.minZ() + index % columns / width);
            var replacement = index < columns ? Blocks.BEDROCK.defaultBlockState()
                    : plan.isOutsideBuildHeight(pos) ? Blocks.AIR.defaultBlockState() : plan.getBlockState(pos);
            if (destination.getBlockState(pos) != replacement) {
                Clearable.tryClear(level.getBlockEntity(pos));
                if (!level.setBlock(pos, replacement, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE)
                        && destination.getBlockState(pos) != replacement) {
                    throw new IllegalStateException("Could not replace the block at " + pos);
                }
            }
            if (replacement.hasBlockEntity()) {
                var contents = plan.getBlockEntity(pos);
                var placed = level.getBlockEntity(pos);
                if (contents != null && placed != null && contents.getType() == placed.getType()) {
                    var registries = level.registryAccess();
                    placed.loadWithComponents(contents.saveWithoutMetadata(registries), registries);
                    placed.setChanged();
                }
            }
        }
        if (job.next == size) {
            if (range == null || range.covers(job.chunk)) {
                destination.setAllStarts(Map.of());
                destination.setAllReferences(Map.of());
            }
            state.apply(job.chunk, job.request.profile(), range);
            state.requests.remove(job.chunk.toLong());
            state.running = null;
            release(level, job.chunk);
            tell(level, job.request, sample.decorated() ? "faster_creative.generator_done" : "faster_creative.generator_done_base",
                    job.chunk.x, job.chunk.z);
        } else if (level.getGameTime() % 20 == 0) {
            tell(level, job.request, "faster_creative.generator_progress", job.next * 100 / size);
        }
    }

    private static void fail(ServerLevel level, GeneratedRegions state, ChunkPos pos, GeneratedRegions.Request request,
                             RuntimeException failure) {
        state.requests.remove(pos.toLong());
        state.running = null;
        state.setDirty();
        release(level, pos);
        FasterCreative.LOGGER.error("Could not generate creative terrain at {}", pos, failure);
        tell(level, request, "faster_creative.generator_failed");
    }

    static void hold(ServerLevel level, ChunkPos pos) { level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos); }
    static void release(ServerLevel level, ChunkPos pos) { level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos); }

    private static void tell(ServerLevel level, GeneratedRegions.Request request, String message, Object... values) {
        var player = level.getServer().getPlayerList().getPlayer(request.player());
        if (player != null && player.serverLevel() == level) {
            player.displayClientMessage(Component.translatable(message, values), true);
        }
    }
}
