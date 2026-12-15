package dev.fastercreative;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** A durable return point, written before constructing or loading another role. */
public final class RoleStateStorage {
    private RoleStateStorage() {}

    private static Path returnFile(ServerPlayer player) {
        return player.getServer().getWorldPath(LevelResource.ROOT).resolve(CreativeSettings.DIRECTORY)
                .resolve("return_states").resolve(player.getGameProfile().getId() + ".dat");
    }

    public static void captureReturn(ServerPlayer player) throws IOException {
        if (PlayerRoles.creative(player)) throw new IOException("A creative role cannot replace the survival return point");
        var tag = player.saveWithoutId(new CompoundTag());
        tag.putString("faster_creative:role", "survival");
        tag.putUUID("faster_creative:account", player.getGameProfile().getId());
        write(returnFile(player), tag);
    }

    public static CompoundTag readReturn(ServerPlayer player) throws IOException {
        var path = returnFile(player);
        if (!Files.isRegularFile(path)) throw new IOException("The survival return point is missing; return was blocked");
        var tag = NbtIo.readCompressed(path, NbtAccounter.create(64L * 1024 * 1024));
        var dimension = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("Dimension"));
        if (!tag.hasUUID("faster_creative:account")
                || !tag.getUUID("faster_creative:account").equals(player.getGameProfile().getId())
                || !"survival".equals(tag.getString("faster_creative:role"))
                || dimension == null || dimension.getNamespace().equals(FasterCreative.MOD_ID)
                        && dimension.getPath().startsWith("creative/")) {
            throw new IOException("The survival return point does not belong to this account and role");
        }
        return tag;
    }

    public static void write(Path file, CompoundTag tag) throws IOException {
        Files.createDirectories(file.getParent());
        var temporary = Files.createTempFile(file.getParent(), "role-state-", ".tmp");
        try {
            NbtIo.writeCompressed(tag, temporary);
            if (Files.isRegularFile(file)) Files.copy(file, file.resolveSibling(file.getFileName() + "_old"), StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
