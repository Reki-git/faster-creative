package dev.fastercreative;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.PrimaryLevelData;

final class CreativeDimensionData extends SavedData {
    private final String terrain;
    private final long seed;
    private final boolean structures;
    private final boolean bonusChest;
    private final CompoundTag saved;
    private CompoundTag configuredRules;
    private PrimaryLevelData data;

    CreativeDimensionData(String terrain, CreativeSettings settings) {
        this(terrain, WorldOptions.parseSeed(settings.seed()).orElseGet(WorldOptions::randomSeed),
                settings.structures(), settings.bonusChest(), new CompoundTag(), settings.rules().copy());
    }

    private CreativeDimensionData(String terrain, long seed, boolean structures, boolean bonusChest, CompoundTag saved, CompoundTag configuredRules) {
        this.terrain = terrain;
        this.seed = seed;
        this.structures = structures;
        this.bonusChest = bonusChest;
        this.saved = saved;
        this.configuredRules = configuredRules;
    }

    static CreativeDimensionData load(CompoundTag tag, HolderLookup.Provider registries) {
        return new CreativeDimensionData(tag.getString("terrain"), tag.getLong("seed"), tag.getBoolean("structures"),
                tag.getBoolean("bonus_chest"), tag.getCompound("level"), tag.getCompound("configured_rules"));
    }

    String terrain() {
        return terrain;
    }

    long seed() {
        return seed;
    }

    boolean structures() {
        return structures;
    }

    boolean bonusChest() {
        return bonusChest;
    }

    PrimaryLevelData createLevelData(CreativeSettings settings, boolean flat) {
        var kind = flat ? PrimaryLevelData.SpecialWorldProperty.FLAT : PrimaryLevelData.SpecialWorldProperty.NONE;
        var options = new WorldOptions(seed, structures, bonusChest);
        if (saved.isEmpty()) {
            GameRules rules = new GameRules(new Dynamic<>(NbtOps.INSTANCE, settings.rules()));
            rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
            var levelSettings = new LevelSettings("Creative", GameType.CREATIVE, false, settings.difficulty(),
                    true, rules, settings.dataConfiguration());
            data = new PrimaryLevelData(levelSettings, options, kind, Lifecycle.stable());
        } else {
            if (!saved.contains("DragonFight")) {
                saved.put("DragonFight", EndDragonFight.Data.CODEC.encodeStart(NbtOps.INSTANCE, EndDragonFight.Data.DEFAULT).getOrThrow());
            }
            var dynamic = new Dynamic<>(NbtOps.INSTANCE, saved);
            var levelSettings = LevelSettings.parse(dynamic, settings.dataConfiguration()).withGameType(GameType.CREATIVE);
            data = PrimaryLevelData.parse(dynamic, levelSettings, kind, options, Lifecycle.stable());
            if (!configuredRules.equals(settings.rules())) {
                data.getGameRules().assignFrom(new GameRules(new Dynamic<>(NbtOps.INSTANCE, settings.rules())), null);
                data.getGameRules().getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
                configuredRules = settings.rules().copy();
                setDirty();
            }
        }
        return data;
    }

    void configuredRules(CompoundTag rules) {
        configuredRules = rules.copy();
        setDirty();
    }

    void capture(ServerLevel level) {
        data.setWorldBorder(level.getWorldBorder().createSettings());
        if (level.getDragonFight() != null) data.setEndDragonFightData(level.getDragonFight().saveData());
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("terrain", terrain);
        tag.putLong("seed", seed);
        tag.putBoolean("structures", structures);
        tag.putBoolean("bonus_chest", bonusChest);
        tag.put("configured_rules", configuredRules.copy());
        if (data != null) {
            var properties = new CompoundTag();
            properties.putString("LevelName", "Creative");
            properties.putInt("GameType", GameType.CREATIVE.getId());
            properties.putInt("Difficulty", data.getDifficulty().getId());
            properties.putBoolean("DifficultyLocked", data.isDifficultyLocked());
            properties.put("GameRules", data.getGameRules().createTag());
            properties.put("DragonFight", EndDragonFight.Data.CODEC.encodeStart(NbtOps.INSTANCE, data.endDragonFightData()).getOrThrow());
            properties.putLong("Time", data.getGameTime());
            properties.putLong("DayTime", data.getDayTime());
            properties.putInt("clearWeatherTime", data.getClearWeatherTime());
            properties.putInt("rainTime", data.getRainTime());
            properties.putBoolean("raining", data.isRaining());
            properties.putInt("thunderTime", data.getThunderTime());
            properties.putBoolean("thundering", data.isThundering());
            properties.putBoolean("initialized", data.isInitialized());
            properties.putInt("SpawnX", data.getSpawnPos().getX());
            properties.putInt("SpawnY", data.getSpawnPos().getY());
            properties.putInt("SpawnZ", data.getSpawnPos().getZ());
            properties.putFloat("SpawnAngle", data.getSpawnAngle());
            data.getWorldBorder().write(properties);
            tag.put("level", properties);
        } else {
            tag.put("level", saved.copy());
        }
        return tag;
    }
}
