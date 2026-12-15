package dev.fastercreative;

import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public record GenerationRange(int minX, int minZ, int maxX, int maxZ) {
    public static final int DEFAULT_SIZE = 16;
    public static final int MAX_SIZE = 64;

    public static boolean validSize(int size) { return size >= 1 && size <= MAX_SIZE; }

    public static GenerationRange centered(BlockPos pos, int size) {
        int x = pos.getX() - (size - 1) / 2;
        int z = pos.getZ() - (size - 1) / 2;
        return new GenerationRange(x, z, x + size - 1, z + size - 1);
    }

    public Stream<ChunkPos> chunks() {
        return ChunkPos.rangeClosed(new ChunkPos(minX >> 4, minZ >> 4), new ChunkPos(maxX >> 4, maxZ >> 4));
    }

    public boolean contains(int x, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }

    public boolean covers(ChunkPos chunk) {
        return contains(chunk.getMinBlockX(), chunk.getMinBlockZ()) && contains(chunk.getMaxBlockX(), chunk.getMaxBlockZ());
    }

    GenerationRange clippedTo(ChunkPos chunk) {
        return new GenerationRange(Math.max(minX, chunk.getMinBlockX()), Math.max(minZ, chunk.getMinBlockZ()),
                Math.min(maxX, chunk.getMaxBlockX()), Math.min(maxZ, chunk.getMaxBlockZ()));
    }

    public BoundingBox outline(int minY, int maxY) {
        return new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    void save(CompoundTag tag) { tag.putIntArray("range", new int[]{minX, minZ, maxX, maxZ}); }

    static GenerationRange load(CompoundTag tag) {
        var values = tag.getIntArray("range");
        if (values.length != 4 || !validSize(values[2] - values[0] + 1) || !validSize(values[3] - values[1] + 1)) return null;
        return new GenerationRange(values[0], values[1], values[2], values[3]);
    }
}
