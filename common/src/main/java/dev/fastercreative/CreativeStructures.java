package dev.fastercreative;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

public final class CreativeStructures {
    record Plan(StructureStart start, ChunkGenerator generator, long seed) {
        BoundingBox bounds() { return start.getBoundingBox(); }
    }

    static final class Rejected extends IllegalArgumentException {
        Rejected(String key) { super(key); }
    }

    private CreativeStructures() {}

    static Plan prepare(ServerLevel level, ServerLevel source, ResourceLocation id, BlockPos position) {
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(id);
        if (structure == null) throw new Rejected("faster_creative.structure_failed");
        var origin = new ChunkPos(position);
        var chunks = source.getChunkSource();
        var generator = chunks.getGenerator();
        var generated = structure.generate(source.registryAccess(), generator, generator.getBiomeSource(),
                chunks.randomState(), source.getStructureManager(), source.getSeed(), origin, 0, source, biome -> true);
        if (!generated.isValid()) throw new Rejected("faster_creative.structure_failed");
        var original = generated.getBoundingBox();
        int dx = position.getX() - original.minX();
        int dy = position.getY() - original.minY();
        int dz = position.getZ() - original.minZ();
        generated.getPieces().forEach(piece -> piece.move(dx, dy, dz));
        var start = new StructureStart(structure, origin, 0, new PiecesContainer(generated.getPieces()));
        var plan = new Plan(start, generator, source.getSeed());
        validate(level, plan);
        return plan;
    }

    private static void validate(ServerLevel level, Plan plan) {
        var box = plan.bounds();
        long chunks = (long) (section(box.maxX()) - section(box.minX()) + 1)
                * (section(box.maxZ()) - section(box.minZ()) + 1);
        if (chunks > 256 || chunks < 1 || box.minY() < level.getMinBuildHeight() || box.maxY() >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(new BlockPos(box.minX(), box.minY(), box.minZ()))
                || !level.getWorldBorder().isWithinBounds(new BlockPos(box.maxX(), box.maxY(), box.maxZ()))) {
            throw new Rejected("faster_creative.structure_too_large");
        }
        var origin = plan.start().getChunkPos();
        var previous = level.getChunk(origin.x, origin.z).getStartForStructure(plan.start().getStructure());
        if (previous != null && previous.isValid()) throw new Rejected("faster_creative.structure_start_occupied");
        if (GeneratedRegions.generating(level, origin)) throw new Rejected("faster_creative.generator_busy");
        for (int x = section(box.minX()); x <= section(box.maxX()); x++) {
            for (int z = section(box.minZ()); z <= section(box.maxZ()); z++) {
                if (GeneratedRegions.generating(level, new ChunkPos(x, z))) throw new Rejected("faster_creative.generator_busy");
            }
        }
    }

    static final class Job {
        final Plan plan;
        final GeneratedRegions.Profile profile;
        final ResourceLocation structure;
        final UUID requestPlayer;
        final List<Long> chunks;
        final StructurePlacementRegion staged;
        int planned;
        Iterator<Map.Entry<BlockPos, BlockState>> blocks;
        Iterator<Entity> entities;

        Job(ServerLevel level, Plan plan, GeneratedRegions.Profile profile, ResourceLocation structure,
            UUID requestPlayer, List<Long> chunks) {
            this.plan = plan;
            this.profile = profile;
            this.structure = structure;
            this.requestPlayer = requestPlayer;
            this.chunks = chunks;
            var origin = plan.start().getChunkPos();
            staged = new StructurePlacementRegion(level, level.getChunk(origin.x, origin.z), Set.copyOf(chunks));
        }
    }

    static void enqueue(ServerPlayer player, Plan plan, GeneratedRegions.Profile profile, ResourceLocation structure) {
        var level = player.serverLevel();
        validate(level, plan);
        var box = plan.bounds();
        var chunks = IntStream.rangeClosed(section(box.minX()), section(box.maxX())).boxed()
                .flatMap(x -> IntStream.rangeClosed(section(box.minZ()), section(box.maxZ()))
                        .mapToObj(z -> ChunkPos.asLong(x, z))).toList();
        var regions = GeneratedRegions.get(level);
        if (regions.structure != null || !regions.reserveStructure(chunks)) throw new Rejected("faster_creative.generator_busy");
        try {
            regions.structure = new Job(level, plan, profile, structure, player.getUUID(), chunks);
        } catch (RuntimeException failure) {
            regions.releaseStructure(chunks);
            throw failure;
        }
    }

    public static void tick(ServerLevel level) {
        var regions = GeneratedRegions.get(level);
        var job = regions.structure;
        if (job == null) return;
        try {
            if (job.planned < job.chunks.size()) {
                var chunk = new ChunkPos(job.chunks.get(job.planned++));
                var clip = new BoundingBox(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                        chunk.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
                job.plan.start().placeInChunk(job.staged, level.structureManager(), job.plan.generator(),
                        RandomSource.create(job.plan.seed() ^ chunk.toLong()), clip, chunk);
                return;
            }
            if (job.blocks == null) {
                job.staged.blockEntities.forEach((pos, entity) -> job.staged.blocks.putIfAbsent(pos, entity.getBlockState()));
                job.blocks = job.staged.blocks.entrySet().iterator();
            }
            if (job.blocks.hasNext()) {
                for (int i = 0; i < 512 && job.blocks.hasNext(); i++) {
                    var entry = job.blocks.next();
                    placeBlock(level, job, entry.getKey(), entry.getValue());
                }
                return;
            }
            if (job.entities == null) job.entities = job.staged.entities.values().iterator();
            if (job.entities.hasNext()) {
                for (int i = 0; i < 16 && job.entities.hasNext(); i++) level.addFreshEntity(job.entities.next());
                return;
            }
            finish(level, regions, job);
        } catch (RuntimeException failure) {
            if (!(failure instanceof Rejected)) FasterCreative.LOGGER.error("Could not place creative structure {}", job.structure, failure);
            release(regions, job);
            tell(level, job, failure instanceof Rejected ? failure.getMessage() : "faster_creative.structure_failed");
        }
    }

    private static void placeBlock(ServerLevel level, Job job, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos) != state) {
            Clearable.tryClear(level.getBlockEntity(pos));
            if (!level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS)
                    && level.getBlockState(pos) != state) throw new IllegalStateException("Could not place structure block at " + pos);
        }
        if (state.hasBlockEntity()) {
            var template = job.staged.blockEntities.get(pos);
            var placed = level.getBlockEntity(pos);
            if (template != null && placed != null && template.getType() == placed.getType()) {
                var registries = level.registryAccess();
                placed.loadWithComponents(template.saveWithoutMetadata(registries), registries);
                placed.setChanged();
                level.getChunkSource().blockChanged(pos);
            }
        }
    }

    private static void finish(ServerLevel level, GeneratedRegions regions, Job job) {
        var start = job.plan.start();
        var origin = start.getChunkPos();
        var anchor = level.getChunk(origin.x, origin.z);
        level.structureManager().setStartForStructure(SectionPos.bottomOf(anchor), start.getStructure(), start, anchor);
        anchor.setUnsaved(true);
        for (long key : job.chunks) {
            var pos = new ChunkPos(key);
            var chunk = level.getChunk(pos.x, pos.z);
            level.structureManager().addReferenceForStructure(SectionPos.bottomOf(chunk), start.getStructure(), origin.toLong(), chunk);
            chunk.setUnsaved(true);
        }
        for (long key : job.chunks) regions.apply(new ChunkPos(key), job.profile);
        job.staged.scheduleTicks();
        release(regions, job);
        tell(level, job, "faster_creative.structure_generated", StructureNames.display(job.structure.toString()));
    }

    private static void release(GeneratedRegions regions, Job job) {
        regions.releaseStructure(job.chunks);
        regions.structure = null;
    }

    private static void tell(ServerLevel level, Job job, String key, Object... values) {
        var player = level.getServer().getPlayerList().getPlayer(job.requestPlayer);
        if (player != null && player.serverLevel() == level) {
            player.displayClientMessage(Component.translatable(key, values), true);
        }
    }

    private static int section(int position) {
        return SectionPos.blockToSectionCoord(position);
    }
}
