package dev.fastercreative;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class StartupProgress {
    public static final int PREPARING = 4;
    public static final int STARTING = 18;
    public static final int MODS = 30;
    public static final int RESOURCES = 40;
    public static final int PRELOADED = 72;
    public static final int DATA_PACKS = 75;
    public static final int SERVER = 90;
    public static final int READY = 100;
    private static final String PREFIX = "progress-";

    private StartupProgress() {}

    static int resourceProgress(float loaded) {
        return RESOURCES + 2 * Math.round(15 * Math.clamp(loaded, 0.0F, 1.0F));
    }

    static void mark(Path control, int progress) throws IOException {
        // Unique files let the parent read progress while the worker publishes the next milestone.
        Files.createFile(control.resolve(PREFIX + progress));
    }

    static int latest(Path control, int previous) throws IOException {
        int latest = previous;
        try (var markers = Files.newDirectoryStream(control, PREFIX + "*")) {
            for (var marker : markers) {
                String value = marker.getFileName().toString().substring(PREFIX.length());
                try {
                    int progress = Integer.parseInt(value);
                    if (progress >= PREPARING && progress < READY) latest = Math.max(latest, progress);
                } catch (NumberFormatException ignored) {
                    // Only the worker's numeric milestones contribute to the progress bar.
                }
            }
        } catch (NoSuchFileException exited) {
            // The child may have exited and removed its control directory after the process probe.
        }
        return latest;
    }

    static String label(int progress) {
        if (progress >= READY) return "faster_creative.progress.ready";
        if (progress >= SERVER) return "faster_creative.progress.server";
        if (progress >= DATA_PACKS) return "faster_creative.progress.datapacks";
        if (progress >= PRELOADED) return "faster_creative.progress.preloaded";
        if (progress >= RESOURCES) return "faster_creative.progress.resources";
        if (progress >= MODS) return "faster_creative.progress.mods";
        if (progress >= STARTING) return "faster_creative.progress.launcher";
        return "faster_creative.progress.files";
    }
}
