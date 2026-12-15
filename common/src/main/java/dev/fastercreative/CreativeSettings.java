package dev.fastercreative;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;

public record CreativeSettings(boolean enabled, String seed, String preset, boolean structures,
                               boolean bonusChest, CompoundTag rules, Difficulty difficulty, DataPackConfig packs,
                               int networkPort, List<String> dimensions) {
    public static final String DIRECTORY = "faster_creative";
    public static final String CHILD = "world";
    public static final String OVERWORLD = "minecraft:overworld";
    public static final String NETHER = "minecraft:the_nether";
    public static final String END = "minecraft:the_end";
    public static final String FLAT = "minecraft:flat";
    public static final String COPY_OVERWORLD = "faster_creative:copy_overworld";
    public static final String LEGACY_PREFIX = "faster_creative:legacy/";
    public static final List<String> OVERWORLD_PRESETS = List.of("minecraft:normal", "minecraft:flat",
            "minecraft:large_biomes", "minecraft:amplified", "minecraft:single_biome_surface", COPY_OVERWORLD);
    private static final String SETTINGS = "settings.nbt";
    private static final String APPLIED = "faster_creative_settings_applied.nbt";
    private static final String CHILD_MARKER = "faster_creative_child";

    public CreativeSettings {
        // Generation is fixed, even when a caller supplies different options.
        preset = FLAT;
        structures = false;
        bonusChest = false;
        dimensions = List.of(OVERWORLD);
        rules = rules.copy();
        for (String rule : List.of("doMobSpawning", "doPatrolSpawning", "doTraderSpawning")) {
            if (!rules.contains(rule)) rules.putString(rule, "false");
        }
    }

    public static CreativeSettings defaults() {
        return new CreativeSettings(false, "", FLAT, false, false, new CompoundTag(),
                Difficulty.NORMAL, DataPackConfig.DEFAULT, 0, List.of(OVERWORLD));
    }

    public static Path childPath(Path parentWorld) {
        return parentWorld.resolve(DIRECTORY).resolve(CHILD);
    }

    public static boolean isChild(Path world) {
        return Files.isRegularFile(world.resolve(CHILD_MARKER));
    }

    public static void markChild(Path world) throws IOException {
        if (Files.isSymbolicLink(world) || Files.isSymbolicLink(world.getParent())) {
            throw new IOException("The creative sub-save must be inside the parent save");
        }
        Files.createDirectories(world);
        Files.writeString(world.resolve(CHILD_MARKER), "../..");
    }

    public static CreativeSettings read(Path world) throws IOException {
        return readFile(world.resolve(DIRECTORY).resolve(SETTINGS));
    }

    public static CreativeSettings readApplied(Path child) throws IOException {
        return readFile(child.resolve(APPLIED));
    }

    private static CreativeSettings readFile(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return defaults();
        }
        CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.create(1024 * 1024));
        DataPackConfig packs = tag.contains("enabled_packs", Tag.TAG_LIST)
                ? new DataPackConfig(readNames(tag, "enabled_packs"), readNames(tag, "disabled_packs"))
                : DataPackConfig.DEFAULT;
        Difficulty difficulty = tag.contains("difficulty", Tag.TAG_INT)
                ? Difficulty.byId(tag.getInt("difficulty")) : Difficulty.NORMAL;
        return new CreativeSettings(tag.getBoolean("enabled"), tag.getString("seed"),
                FLAT, false,
                tag.getBoolean("bonus_chest"), tag.getCompound("rules"), difficulty, packs,
                Math.clamp(tag.getInt("network_port"), 0, 65535), List.of(OVERWORLD));
    }

    public void write(Path world) throws IOException {
        if (isChild(world)) {
            throw new IOException("A creative child cannot have another creative child");
        }
        writeFile(world.resolve(DIRECTORY).resolve(SETTINGS));
    }

    public void writeApplied(Path child) throws IOException {
        writeFile(child.resolve(APPLIED));
    }

    private void writeFile(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("enabled", enabled);
        tag.putString("seed", seed);
        tag.putString("preset", preset);
        tag.putBoolean("structures", structures);
        tag.putBoolean("bonus_chest", bonusChest);
        tag.put("rules", rules.copy());
        tag.putInt("difficulty", difficulty.getId());
        tag.putInt("network_port", networkPort);
        tag.put("dimensions", writeNames(dimensions));
        tag.put("enabled_packs", writeNames(packs.getEnabled()));
        tag.put("disabled_packs", writeNames(packs.getDisabled()));
        Path temporary = Files.createTempFile(file.getParent(), "settings-", ".nbt");
        try {
            NbtIo.writeCompressed(tag, temporary);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public CreativeSettings withEnabled(boolean value) {
        return new CreativeSettings(value, seed, preset, structures, bonusChest, rules, difficulty, packs, networkPort, dimensions);
    }

    public CreativeSettings withWorldOptions(String seed, String preset, boolean structures, boolean bonusChest) {
        return new CreativeSettings(enabled, seed, preset, structures, bonusChest, rules, difficulty, packs, networkPort, dimensions);
    }

    public CreativeSettings withRules(CompoundTag value) {
        return new CreativeSettings(enabled, seed, preset, structures, bonusChest, value, difficulty, packs, networkPort, dimensions);
    }

    public CreativeSettings withDifficulty(Difficulty value) {
        return new CreativeSettings(enabled, seed, preset, structures, bonusChest, rules, value, packs, networkPort, dimensions);
    }

    public CreativeSettings withPacks(DataPackConfig value) {
        return new CreativeSettings(enabled, seed, preset, structures, bonusChest, rules, difficulty, value, networkPort, dimensions);
    }

    public CreativeSettings withNetworkPort(int value) {
        return new CreativeSettings(enabled, seed, preset, structures, bonusChest, rules, difficulty, packs, value, dimensions);
    }

    public CreativeSettings withDimensions(List<String> value) {
        return new CreativeSettings(enabled, seed, preset, structures, bonusChest, rules, difficulty, packs, networkPort, value);
    }

    public String terrainFor(String dimension) {
        if (dimension.equals(OVERWORLD)) return preset;
        if (dimension.startsWith(LEGACY_PREFIX)) {
            String name = dimension.substring(LEGACY_PREFIX.length());
            int separator = name.indexOf('/');
            if (separator > 0) return name.substring(0, separator) + ":" + name.substring(separator + 1);
        }
        return dimension;
    }

    public WorldDataConfiguration dataConfiguration() {
        return new WorldDataConfiguration(packs, FeatureFlags.DEFAULT_FLAGS);
    }

    private static List<String> readNames(CompoundTag tag, String key) {
        ListTag values = tag.getList(key, Tag.TAG_STRING);
        List<String> names = new ArrayList<>(values.size());
        for (int index = 0; index < values.size(); index++) {
            names.add(values.getString(index));
        }
        return names;
    }

    private static ListTag writeNames(List<String> names) {
        ListTag values = new ListTag();
        names.forEach(value -> values.add(StringTag.valueOf(value)));
        return values;
    }
}
