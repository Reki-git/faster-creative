package dev.fastercreative;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

public final class ClientPreload {
    private static CompletableFuture<ChildLaunch> standby;
    private static volatile boolean closing;

    private ClientPreload() {}

    public static void startIfPossible() {
        prepareAfter(CompletableFuture.completedFuture(null));
    }

    private static synchronized void prepareAfter(CompletableFuture<Void> previous) {
        InstalledGame game = FasterCreative.installedGame;
        if (closing || standby != null || game == null || FasterCreative.clientEntrypoint == null || ChildProcess.enabled()) return;
        standby = previous.thenApplyAsync(ignored -> prewarm(game), Thread::startVirtualThread);
    }

    private static ChildLaunch prewarm(InstalledGame game) {
        if (closing) return null;
        try {
            ChildLaunch child = ChildLaunch.prewarm(game);
            if (child != null) FasterCreative.LOGGER.info("Preloading creative background resources. See {}", child.log);
            return child;
        } catch (IOException | RuntimeException failure) {
            FasterCreative.LOGGER.warn("Could not preload the background game for Faster Creative", failure);
            return null;
        }
    }

    static ChildLaunch take() {
        CompletableFuture<ChildLaunch> pending;
        synchronized (ClientPreload.class) {
            pending = standby;
            standby = null;
        }
        if (pending == null) return null;
        ChildLaunch child = pending.join();
        if (child != null && !child.process.isAlive()) {
            child.stopped.join();
            FasterCreative.LOGGER.warn("The preloaded creative background process exited. See {}", child.log);
            return null;
        }
        return child;
    }

    static void rearmAfter(ChildLaunch child) {
        if (child.backgroundClient) prepareAfter(child.stopped);
    }

    public static void shutdown() {
        CompletableFuture<ChildLaunch> pending;
        synchronized (ClientPreload.class) {
            closing = true;
            pending = standby;
            standby = null;
        }
        if (pending != null) {
            pending.thenAccept(child -> {
                if (child != null) child.discardPreload();
            });
        }
    }
}
