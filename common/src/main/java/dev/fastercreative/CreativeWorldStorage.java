package dev.fastercreative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;

final class CreativeWorldStorage {
    private CreativeWorldStorage() {}

    static UUID activeGeneration(Path root) throws IOException {
        return readIdentity(manifest(root), "generation");
    }

    static UUID owner(Path root) throws IOException {
        return readIdentity(ownerFile(root), "owner");
    }

    static void owner(Path root, UUID owner) throws IOException {
        var tag = new CompoundTag();
        tag.putUUID("owner", owner);
        RoleStateStorage.write(ownerFile(root), tag);
    }

    static Path generationPath(Path root, UUID generation) {
        return generation == null ? null : manifest(root).getParent().resolve("generations").resolve(generation.toString());
    }

    static String dataName(UUID generation) {
        return generation == null ? "faster_creative_dimension_flat" : "faster_creative_dimension_flat_" + generation;
    }

    static void activate(Path root, UUID generation, CreativeDimensionData data, HolderLookup.Provider registries)
            throws IOException {
        var header = NbtUtils.addCurrentDataVersion(new CompoundTag());
        header.put("data", data.save(new CompoundTag(), registries));
        RoleStateStorage.write(root.resolve("data").resolve(dataName(generation) + ".dat"), header);
        var manifest = new CompoundTag();
        manifest.putUUID("generation", generation);
        RoleStateStorage.write(manifest(root), manifest);
    }

    private static Path manifest(Path root) {
        return root.resolve(CreativeSettings.DIRECTORY).resolve("creative_generation.nbt");
    }

    private static Path ownerFile(Path root) {
        return root.resolve(CreativeSettings.DIRECTORY).resolve("creative_owner.nbt");
    }

    private static UUID readIdentity(Path path, String key) throws IOException {
        if (Files.notExists(path)) return null;
        var tag = NbtIo.readCompressed(path, NbtAccounter.create(1024 * 1024));
        if (!tag.hasUUID(key)) throw new IOException("Missing " + key + " in " + path);
        return tag.getUUID(key);
    }
}
