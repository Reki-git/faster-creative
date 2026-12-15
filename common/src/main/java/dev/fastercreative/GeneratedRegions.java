package dev.fastercreative;

import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.saveddata.SavedData;

public final class GeneratedRegions extends SavedData {
    record Profile(ResourceLocation dimension, ResourceLocation biome) {
        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putString("dimension", dimension.toString());
            if (biome != null) tag.putString("biome", biome.toString());
            return tag;
        }

        static Profile load(CompoundTag tag) {
            var dimension = ResourceLocation.tryParse(tag.getString("dimension"));
            var biome = tag.contains("biome", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("biome")) : null;
            return dimension == null ? null : new Profile(dimension, biome);
        }
    }

    record Request(Profile profile, UUID player, GenerationRange range) {}

    private static final Factory<GeneratedRegions> FACTORY = new Factory<>(GeneratedRegions::new, GeneratedRegions::load, null);
    private static final String NAME = "faster_creative_generated_regions";
    private final Map<Long, Profile> regions = new LinkedHashMap<>();
    private final Map<Long, Profile[]> columns = new LinkedHashMap<>();
    private final Set<Long> placingStructures = new HashSet<>();
    final Map<Long, Request> requests = new LinkedHashMap<>();
    CreativeTerrain.Job running;
    CreativeStructures.Job structure;

    static GeneratedRegions get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    static ServerLevel source(ServerLevel level, ResourceLocation id) {
        var key = ResourceKey.create(Registries.DIMENSION, id);
        return CreativeDimensions.isCreative(key) ? null : level.getServer().getLevel(key);
    }

    private static Profile at(LevelReader level, BlockPos pos) {
        if (!(level instanceof ServerLevel server) || !CreativeDimensions.managed(server)) return null;
        var data = get(server);
        long chunk = ChunkPos.asLong(pos);
        var partial = data.columns.get(chunk);
        var profile = partial == null ? null : partial[column(pos.getX(), pos.getZ())];
        return profile != null ? profile : data.regions.get(chunk);
    }

    public static DimensionType dimensionAt(LevelReader level, BlockPos pos) {
        var profile = at(level, pos);
        if (profile == null) return level.dimensionType();
        var source = source((ServerLevel) level, profile.dimension());
        return source == null ? level.dimensionType() : source.dimensionType();
    }

    public static int fluidDelay(Fluid fluid, LevelReader level, BlockPos pos) {
        var local = dimensionAt(level, pos);
        return fluid.is(FluidTags.LAVA) && local != level.dimensionType() ? local.ultraWarm() ? 10 : 30
                : fluid.getTickDelay(level);
    }

    public static Holder<Biome> spawnBiome(ServerLevel level, BlockPos pos, Holder<Biome> fallback) {
        var profile = at(level, pos);
        if (profile == null) return fallback;
        if (profile.biome() != null) {
            var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
            return biomes.getHolder(profile.biome()).<Holder<Biome>>map(value -> value).orElse(fallback);
        }
        var source = source(level, profile.dimension());
        if (source == null) return fallback;
        var chunks = source.getChunkSource();
        return chunks.getGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()),
                QuartPos.fromBlock(pos.getZ()), chunks.randomState().sampler());
    }

    public static boolean generating(ServerLevel level, ChunkPos chunk) {
        if (!CreativeDimensions.managed(level)) return false;
        var data = get(level);
        return data.requests.containsKey(chunk.toLong()) || data.placingStructures.contains(chunk.toLong());
    }

    void apply(ChunkPos chunk, Profile profile) {
        regions.put(chunk.toLong(), profile);
        columns.remove(chunk.toLong());
        setDirty();
    }

    void apply(ChunkPos chunk, Profile profile, GenerationRange range) {
        if (range == null || range.covers(chunk)) {
            apply(chunk, profile);
            return;
        }
        var partial = columns.computeIfAbsent(chunk.toLong(), ignored -> new Profile[256]);
        var clip = range.clippedTo(chunk);
        for (int x = clip.minX(); x <= clip.maxX(); x++) {
            for (int z = clip.minZ(); z <= clip.maxZ(); z++) {
                partial[column(x, z)] = profile;
            }
        }
        setDirty();
    }

    boolean enqueue(ChunkPos chunk, Profile profile, UUID player) {
        return enqueue(List.of(chunk.toLong()), new Request(profile, player, null));
    }

    boolean enqueue(GenerationRange range, Profile profile, UUID player) {
        return enqueue(range.chunks().map(ChunkPos::toLong).toList(), new Request(profile, player, range));
    }

    private boolean enqueue(List<Long> chunks, Request request) {
        if (requests.size() + chunks.size() > 50
                || chunks.stream().anyMatch(chunk -> requests.containsKey(chunk) || placingStructures.contains(chunk))) return false;
        chunks.forEach(chunk -> requests.put(chunk, request));
        setDirty();
        return true;
    }

    private static int column(int x, int z) { return (x & 15) + ((z & 15) << 4); }

    boolean reserveStructure(List<Long> chunks) {
        if (chunks.stream().anyMatch(chunk -> requests.containsKey(chunk) || placingStructures.contains(chunk))) return false;
        placingStructures.addAll(chunks);
        return true;
    }

    void releaseStructure(List<Long> chunks) {
        placingStructures.removeAll(chunks);
    }

    private static GeneratedRegions load(CompoundTag tag, HolderLookup.Provider registries) {
        var state = new GeneratedRegions();
        for (Tag entry : tag.getList("regions", Tag.TAG_COMPOUND)) {
            var item = (CompoundTag) entry;
            var profile = Profile.load(item);
            if (profile != null) state.regions.put(item.getLong("chunk"), profile);
        }
        for (Tag entry : tag.getList("pending", Tag.TAG_COMPOUND)) {
            var item = (CompoundTag) entry;
            var profile = Profile.load(item);
            if (profile != null && item.hasUUID("player")) {
                state.requests.put(item.getLong("chunk"), new Request(profile, item.getUUID("player"), GenerationRange.load(item)));
            }
        }
        for (Tag entry : tag.getList("columns", Tag.TAG_COMPOUND)) {
            var item = (CompoundTag) entry;
            var profile = Profile.load(item);
            if (profile == null) continue;
            var partial = state.columns.computeIfAbsent(item.getLong("chunk"), ignored -> new Profile[256]);
            for (int index : item.getIntArray("indices")) if (index >= 0 && index < 256) partial[index] = profile;
        }
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var regionList = new ListTag();
        regions.forEach((chunk, profile) -> {
            var item = profile.save();
            item.putLong("chunk", chunk);
            regionList.add(item);
        });
        var pending = new ListTag();
        requests.forEach((chunk, request) -> {
            var item = request.profile().save();
            item.putLong("chunk", chunk);
            item.putUUID("player", request.player());
            if (request.range() != null) request.range().save(item);
            pending.add(item);
        });
        tag.put("regions", regionList);
        tag.put("pending", pending);
        var columnList = new ListTag();
        columns.forEach((chunk, partial) -> {
            var indices = new LinkedHashMap<Profile, it.unimi.dsi.fastutil.ints.IntArrayList>();
            for (int i = 0; i < partial.length; i++) {
                if (partial[i] != null) indices.computeIfAbsent(partial[i], ignored -> new it.unimi.dsi.fastutil.ints.IntArrayList()).add(i);
            }
            indices.forEach((profile, group) -> {
                var item = profile.save();
                item.putLong("chunk", chunk);
                item.putIntArray("indices", group.toIntArray());
                columnList.add(item);
            });
        });
        tag.put("columns", columnList);
        return tag;
    }
}
