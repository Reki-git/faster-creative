package dev.fastercreative.client;

import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;

public interface ClientBridge {
    void fasterCreative$attach(IntegratedServer server);
    void fasterCreative$pending(Connection connection);
    void fasterCreative$cancelPending(Connection keptConnection);
}
