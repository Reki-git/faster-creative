package dev.fastercreative.client;

import dev.fastercreative.FasterCreative;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

public final class StagedDataPacks {
    private Path directory;

    public Path directory() throws IOException {
        if (directory == null) {
            directory = Files.createTempDirectory("faster-creative-packs-");
        }
        return directory;
    }

    public void copyInto(Path destination) throws IOException {
        if (directory == null) {
            return;
        }
        List<Path> entries;
        try (var files = Files.walk(directory)) {
            entries = files.toList();
        }
        for (Path entry : entries) {
            if (Files.isSymbolicLink(entry)) {
                throw new IOException("Symbolic link in a creative data pack: " + entry.getFileName());
            }
        }
        for (Path entry : entries) {
            Path target = destination.resolve(directory.relativize(entry));
            if (Files.isDirectory(entry)) {
                Files.createDirectories(target);
            } else {
                Files.copy(entry, target);
            }
        }
    }

    public void close() {
        if (directory == null) {
            return;
        }
        try (var files = Files.walk(directory)) {
            for (Path entry : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(entry);
            }
            directory = null;
        } catch (IOException failure) {
            FasterCreative.LOGGER.warn("Could not remove the temporary creative data pack directory", failure);
        }
    }
}
