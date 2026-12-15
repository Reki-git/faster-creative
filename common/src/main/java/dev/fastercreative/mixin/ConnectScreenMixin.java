package dev.fastercreative.mixin;

import dev.fastercreative.client.ConnectAccess;
import io.netty.channel.ChannelFuture;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ConnectScreen.class)
abstract class ConnectScreenMixin implements ConnectAccess {
    @Shadow volatile Connection connection;
    @Shadow ChannelFuture channelFuture;
    @Shadow volatile boolean aborted;

    @Override
    public synchronized void fasterCreative$abort() {
        aborted = true;
        if (channelFuture != null) {
            channelFuture.cancel(true);
            channelFuture = null;
        }
        if (connection != null && connection.isConnected()) {
            connection.disconnect(Component.translatable("disconnect.quitting"));
        }
    }
}
