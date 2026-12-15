package dev.fastercreative.client;

import dev.fastercreative.Admission;
import dev.fastercreative.ControlPacket;
import dev.fastercreative.FasterCreative;
import dev.fastercreative.CreativeDimensions;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.time.Duration;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.world.InteractionHand;

public final class ClientSessions {
    private static volatile Home home;
    private static volatile Handoff handoff;
    private static Phase phase = Phase.MAIN;
    private static int transitionTicks;
    private static Component lastDeath;
    private static boolean childJoined;
    private static boolean releaseReceived;
    private static int reconnectAttempts;
    private static UUID pendingRole;
    private static boolean creativeOwner;

    private ClientSessions() {}

    public static UUID takePendingRole() {
        var role = pendingRole;
        pendingRole = null;
        return role;
    }

    public static boolean creative() {
        Minecraft client = Minecraft.getInstance();
        return phase == Phase.CREATIVE || client.level != null && CreativeDimensions.isCreative(client.level.dimension());
    }

    public static boolean canManageCreative() {
        return creativeOwner && creative();
    }

    public static boolean isBackground(Connection connection) {
        Home current = home;
        return current != null && current.connection() == connection;
    }

    public static boolean use(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.getConnection() == null) {
            return false;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            if (minecraft.player.getItemInHand(hand).is(FasterCreative.saveItem.get())) {
                if (phase == Phase.MAIN || phase == Phase.CREATIVE) {
                    ControlPacket.Request action = hand == InteractionHand.MAIN_HAND
                            ? ControlPacket.Request.USE_MAIN_HAND : ControlPacket.Request.USE_OFF_HAND;
                    send(minecraft.getConnection().getConnection(), action);
                }
                return true;
            }
        }
        return false;
    }

    public static void receive(ControlPacket.ToClient packet) {
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            switch (packet.signal()) {
                case ENTER -> enter(client, packet.port(), packet.message());
                case AT_CREATIVE -> childJoined = phase == Phase.ENTERING;
                case RETURN -> requestReturn();
                case ROLE -> {
                    pendingRole = UUID.fromString(packet.message());
                    creativeOwner = packet.port() != 0;
                }
                default -> { }
            }
        });
    }

    public static void receiveBackground(Connection connection, ControlPacket.ToClient packet) {
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            if (!isBackground(connection)) {
                return;
            }
            if (packet.signal() == ControlPacket.Signal.RETURN && phase != Phase.RECONNECTING) {
                if (!packet.message().isEmpty() && lastDeath == null) {
                    lastDeath = Component.literal(packet.message());
                }
                beginRelease();
                releaseReceived = true;
            } else if (packet.signal() == ControlPacket.Signal.DEATH) {
                noticeDeath(client, Component.literal(packet.message()));
            }
        });
    }

    public static void backgroundDeath(Connection connection, Component message) {
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            if (isBackground(connection)) {
                noticeDeath(client, message);
            }
        });
    }

    private static void noticeDeath(Minecraft client, Component message) {
        boolean first = lastDeath == null;
        lastDeath = message;
        if (first && creative() && client.player != null) {
            client.player.displayClientMessage(Component.translatable("faster_creative.death", message), true);
        }
    }

    private static void enter(Minecraft client, int port, String ticket) {
        if (phase != Phase.MAIN || client.getConnection() == null || client.player == null) {
            return;
        }
        Connection connection = client.getConnection().getConnection();
        IntegratedServer server = client.getSingleplayerServer();
        SocketAddress address = connection.getRemoteAddress();
        if (!Admission.validToken(ticket) || port < 1 || port > 65535) return;
        String host;
        if (server != null && connection.isMemoryConnection()) {
            host = "127.0.0.1";
        } else if (address instanceof InetSocketAddress remote) {
            host = remote.getHostString();
        } else {
            return;
        }
        String endpoint = host.contains(":") ? "[" + host + "]:" + port : host + ":" + port;
        home = new Home(connection, server, address, client.getCurrentServer());
        phase = Phase.ENTERING;
        transitionTicks = 0;
        lastDeath = null;
        childJoined = false;
        KeyMapping.releaseAll();
        var child = new ServerData(Component.translatable("faster_creative.entering").getString(), endpoint, ServerData.Type.LAN);
        handoff = new Handoff(child, ticket);
        // Keep the original transport while unloading its client-side world.
        ((ClientBridge) client).fasterCreative$attach(null);
        try {
            connectRemote(client, child);
        } catch (RuntimeException failure) {
            FasterCreative.LOGGER.warn("Could not join the creative world", failure);
            beginRelease();
        }
    }

    public static String handshakeHost(ServerData server) {
        Handoff current = handoff;
        return current != null && current.server() == server ? Admission.handshakeHost(current.ticket()) : null;
    }

    private static void connectRemote(Minecraft client, ServerData data) {
        ConnectScreen.startConnecting(new RecoveryScreen(), client, ServerAddress.parseString(data.ip), data, false, null);
    }

    private static void connectLocal(Minecraft client, SocketAddress address) {
        Connection connection = Connection.connectToLocalServer(address);
        connection.initiateServerboundPlayConnection(address.toString(), 0,
                new ClientHandshakePacketListenerImpl(connection, client, null, new RecoveryScreen(), false,
                        Duration.ZERO, status -> {}, null));
        connection.send(new ServerboundHelloPacket(client.getUser().getName(), client.getUser().getProfileId()));
        ((ClientBridge) client).fasterCreative$pending(connection);
    }

    public static Component loadingLabel() {
        return switch (phase) {
            case ENTERING -> Component.translatable("faster_creative.entering");
            case RELEASING, RECONNECTING -> Component.translatable("faster_creative.returning");
            default -> null;
        };
    }

    public static void requestReturn() {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null && CreativeDimensions.isCreative(client.level.dimension()) && client.getConnection() != null) {
            KeyMapping.releaseAll();
            send(client.getConnection().getConnection(), ControlPacket.Request.RETURN);
            return;
        }
        if (phase != Phase.CREATIVE || home == null) {
            return;
        }
        KeyMapping.releaseAll();
        beginRelease();
    }

    private static void beginRelease() {
        if (phase != Phase.RELEASING) {
            handoff = null;
            phase = Phase.RELEASING;
            transitionTicks = 0;
            if (home.connection().isConnected()) {
                send(home.connection(), ControlPacket.Request.RETURN);
            }
        }
    }

    public static void tick(Minecraft client) {
        Home current = home;
        if (current == null) {
            return;
        }
        transitionTicks++;
        switch (phase) {
            case ENTERING -> {
                if (childJoined && worldReady(client)) {
                    handoff = null;
                    phase = Phase.CREATIVE;
                    if (lastDeath != null) {
                        client.player.displayClientMessage(Component.translatable("faster_creative.death", lastDeath), true);
                    }
                } else if (client.screen instanceof DisconnectedScreen || transitionTicks >= 20 * 120) {
                    beginRelease();
                }
            }
            case CREATIVE -> {
                if (client.screen instanceof DisconnectedScreen || !current.connection().isConnected()) {
                    beginRelease();
                }
            }
            case RELEASING -> {
                if (transitionTicks > 2 && !current.connection().isConnected()) {
                    reconnect(client);
                } else if (transitionTicks == 20 * 4 && !releaseReceived) {
                    send(current.connection(), ControlPacket.Request.RETURN);
                } else if (transitionTicks >= 20 * 8) {
                    showRecovery(client);
                }
            }
            case RECONNECTING -> {
                if (worldReady(client)) {
                    ((ClientBridge) client).fasterCreative$attach(current.integrated());
                    if (client.player.isDeadOrDying()) {
                        Component message = lastDeath == null ? Component.translatable("death.attack.generic", client.player.getDisplayName()) : lastDeath;
                        client.setScreen(new DeathScreen(message, client.level.getLevelData().isHardcore()));
                    }
                    clear();
                } else if ((client.screen instanceof DisconnectedScreen && transitionTicks >= 20)
                        || transitionTicks >= 20 * 120) {
                    if (reconnectAttempts < 3) {
                        reconnect(client);
                    } else {
                        showRecovery(client);
                    }
                }
            }
            default -> {}
        }
    }

    private static boolean worldReady(Minecraft client) {
        return client.level != null && client.player != null && !(client.screen instanceof ReceivingLevelScreen)
                && !(client.screen instanceof ConnectScreen) && !(client.screen instanceof DisconnectedScreen)
                && !(client.screen instanceof GenericMessageScreen);
    }

    private static void reconnect(Minecraft client) {
        Home current = home;
        reconnectAttempts++;
        phase = Phase.RECONNECTING;
        transitionTicks = 0;
        if (client.screen instanceof ConnectAccess connecting) {
            connecting.fasterCreative$abort();
        }
        if (client.level != null && client.getConnection() != null) {
            client.level.disconnect();
        } else {
            ((ClientBridge) client).fasterCreative$cancelPending(current.connection());
        }
        client.disconnect(new GenericMessageScreen(loadingLabel()));
        try {
            if (current.integrated() != null && current.integrated().isRunning()) {
                connectLocal(client, current.address());
            } else if (current.serverData() != null) {
                connectRemote(client, current.serverData());
            } else {
                showRecovery(client);
            }
        } catch (RuntimeException failure) {
            FasterCreative.LOGGER.warn("Could not return to the main save", failure);
            showRecovery(client);
        }
    }

    private static void showRecovery(Minecraft client) {
        phase = Phase.RECOVERY;
        client.setScreen(new RecoveryScreen());
    }

    public static void shutdown() {
        Home current = home;
        if (current == null) {
            return;
        }
        clear();
        if (current.connection().isConnected()) {
            current.connection().disconnect(Component.translatable("disconnect.quitting"));
        }
        if (current.integrated() != null && !current.integrated().isStopped()) {
            current.integrated().halt(true);
        }
    }

    private static void send(Connection connection, ControlPacket.Request action) {
        connection.send(new ServerboundCustomPayloadPacket(new ControlPacket.ToServer(action)));
    }

    private static void clear() {
        home = null;
        handoff = null;
        phase = Phase.MAIN;
        transitionTicks = 0;
        lastDeath = null;
        childJoined = false;
        releaseReceived = false;
        reconnectAttempts = 0;
    }

    private enum Phase {
        MAIN, ENTERING, CREATIVE, RELEASING, RECONNECTING, RECOVERY
    }

    private record Home(Connection connection, IntegratedServer integrated, SocketAddress address, ServerData serverData) {}
    private record Handoff(ServerData server, String ticket) {}

    private static final class RecoveryScreen extends Screen {
        private RecoveryScreen() {
            super(Component.translatable("faster_creative.return_failed"));
        }

        @Override
        protected void init() {
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                    Component.translatable("faster_creative.retry"), button -> {
                        if (home == null) {
                            minecraft.setScreen(new TitleScreen());
                        } else if (home.connection().isConnected()) {
                            phase = Phase.RECOVERY;
                            beginRelease();
                            minecraft.setScreen(new GenericMessageScreen(loadingLabel()));
                        } else {
                            reconnectAttempts = 0;
                            reconnect(minecraft);
                        }
                    }).bounds(width / 2 - 100, height / 2, 200, 20).build());
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                    Component.translatable("menu.quit"), button -> minecraft.stop())
                    .bounds(width / 2 - 100, height / 2 + 24, 200, 20).build());
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            super.render(graphics, mouseX, mouseY, delta);
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 26, 0xFFFFFF);
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }
    }
}
