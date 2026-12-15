package dev.fastercreative;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.ScheduledTick;

/** Records structure writes while letting pieces read the planned blocks over the existing terrain. */
final class StructurePlacementRegion extends WorldGenRegion {
    private final ServerLevel destination;
    private final Set<Long> footprint;
    private final StagedTicks<Block> blockTicks = new StagedTicks<>();
    private final StagedTicks<Fluid> fluidTicks = new StagedTicks<>();
    final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    final Map<BlockPos, BlockEntity> blockEntities = new LinkedHashMap<>();
    final Map<UUID, Entity> entities = new LinkedHashMap<>();

    StructurePlacementRegion(ServerLevel level, ChunkAccess anchor, Set<Long> footprint) {
        super(level, StaticCache2D.<GenerationChunkHolder>create(anchor.getPos().x, anchor.getPos().z, 0,
                        (x, z) -> new GenerationChunkHolder(anchor.getPos()) {
                            @Override public int getTicketLevel() { return 0; }
                            @Override public int getQueueLevel() { return 0; }
                        }),
                ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES), anchor);
        this.destination = level;
        this.footprint = footprint;
    }

    @Override public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
        return destination.getChunk(x, z, status, load);
    }

    @Override public boolean ensureCanWrite(BlockPos pos) {
        return footprint.contains(ChunkPos.asLong(pos)) && !isOutsideBuildHeight(pos)
                && destination.getWorldBorder().isWithinBounds(pos);
    }

    @Override public BlockState getBlockState(BlockPos pos) {
        var block = blocks.get(pos);
        return block == null ? destination.getBlockState(pos) : block;
    }

    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }

    @Override public BlockEntity getBlockEntity(BlockPos pos) {
        var existing = blockEntities.get(pos);
        if (existing != null) return existing;
        var planned = blocks.get(pos);
        if (planned != null) {
            if (!(planned.getBlock() instanceof EntityBlock factory)) return null;
            var created = factory.newBlockEntity(pos.immutable(), planned);
            if (created != null) blockEntities.put(pos.immutable(), created);
            return created;
        }
        var live = destination.getBlockEntity(pos);
        if (live == null || !ensureCanWrite(pos)) return null;
        var registries = destination.registryAccess();
        var copy = BlockEntity.loadStatic(pos.immutable(), getBlockState(pos), live.saveWithFullMetadata(registries), registries);
        if (copy != null) blockEntities.put(pos.immutable(), copy);
        return copy;
    }

    @Override public boolean setBlock(BlockPos pos, BlockState state, int flags, int recursion) {
        if (!ensureCanWrite(pos)) return false;
        var key = pos.immutable();
        if (blocks.size() >= 250_000 && !blocks.containsKey(key)) throw new CreativeStructures.Rejected("faster_creative.structure_too_large");
        if (getBlockState(pos).getBlock() != state.getBlock()) blockEntities.remove(key);
        blocks.put(key, state);
        return true;
    }

    @Override public boolean destroyBlock(BlockPos pos, boolean drop, Entity breaker, int recursion) {
        return !getBlockState(pos).isAir() && setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    @Override public boolean addFreshEntity(Entity entity) {
        if (!ensureCanWrite(entity.blockPosition())) return false;
        entity.getSelfAndPassengers().forEach(member -> entities.putIfAbsent(member.getUUID(), member));
        return true;
    }

    @Override public LevelTickAccess<Block> getBlockTicks() { return blockTicks; }
    @Override public LevelTickAccess<Fluid> getFluidTicks() { return fluidTicks; }

    void scheduleTicks() {
        blockTicks.submit(destination.getBlockTicks());
        fluidTicks.submit(destination.getFluidTicks());
    }

    private final class StagedTicks<T> extends LevelChunkTicks<T> implements LevelTickAccess<T> {
        @Override public boolean willTickThisTick(BlockPos pos, T type) { return false; }

        @Override public void schedule(ScheduledTick<T> tick) {
            if (ensureCanWrite(tick.pos())) {
                super.schedule(new ScheduledTick<>(tick.type(), tick.pos().immutable(),
                        Math.max(0L, tick.triggerTick() - destination.getGameTime()), tick.priority(), tick.subTickOrder()));
            }
        }

        void submit(LevelTickAccess<T> target) {
            for (var tick = poll(); tick != null; tick = poll()) {
                target.schedule(new ScheduledTick<>(tick.type(), tick.pos(), destination.getGameTime() + tick.triggerTick(),
                        tick.priority(), destination.nextSubTickCount()));
            }
        }
    }
}
