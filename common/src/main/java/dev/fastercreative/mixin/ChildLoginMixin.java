package dev.fastercreative.mixin;

import com.mojang.authlib.GameProfile;
import dev.fastercreative.ChildProcess;
import dev.fastercreative.WorldSessions;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLoginPacketListenerImpl.class)
abstract class ChildLoginMixin {
    @Shadow @Final MinecraftServer server;
    @Shadow @Final Connection connection;
    @Shadow String requestedUsername;
    @Shadow public abstract void disconnect(Component reason);
    @Shadow abstract void startClientVerification(GameProfile profile);

    @Inject(method = "handleHello", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$verifyAdmission(ServerboundHelloPacket packet, CallbackInfo callback) {
        if (!WorldSessions.isChild(server)) return;
        callback.cancel();
        var profile = ChildProcess.admit(connection, packet.name(), connection.getRemoteAddress());
        if (profile == null) {
            disconnect(Component.translatable("faster_creative.child_denied"));
            return;
        }
        requestedUsername = profile.getName();
        startClientVerification(profile);
    }
}
