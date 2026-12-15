package dev.fastercreative.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import dev.fastercreative.ChildProcess;
import dev.fastercreative.ClientPreload;
import dev.fastercreative.StartupProgress;
import dev.fastercreative.client.BackgroundWorld;
import dev.fastercreative.client.ClientBridge;
import dev.fastercreative.client.ClientSessions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin implements ClientBridge {
    @Shadow private IntegratedServer singleplayerServer;
    @Shadow private boolean isLocalServer;
    @Shadow private int rightClickDelay;
    @Shadow private Connection pendingConnection;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fasterCreative$reportBackgroundLoading(CallbackInfo callback) {
        if (ChildProcess.backgroundClient()) {
            ChildProcess.reportProgress(StartupProgress.RESOURCES);
        }
    }

    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$limitWorkerRendering(CallbackInfoReturnable<Integer> callback) {
        if (ChildProcess.backgroundClient() && BackgroundWorld.preloaded()) callback.setReturnValue(10);
    }

    @ModifyArg(method = "run", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;setPriority(I)V"), index = 0)
    private int fasterCreative$keepWorkerAtNormalPriority(int priority) {
        return ChildProcess.backgroundClient() ? Thread.NORM_PRIORITY : priority;
    }

    @Inject(method = "createUserApiService", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$useLocalWorkerProfile(CallbackInfoReturnable<UserApiService> callback) {
        if (ChildProcess.backgroundClient()) callback.setReturnValue(UserApiService.OFFLINE);
    }

    @Override
    public void fasterCreative$attach(IntegratedServer server) {
        singleplayerServer = server;
        isLocalServer = server != null;
    }

    @Override
    public void fasterCreative$pending(Connection connection) {
        pendingConnection = connection;
    }

    @Override
    public void fasterCreative$cancelPending(Connection keptConnection) {
        if (pendingConnection != null && pendingConnection != keptConnection) {
            pendingConnection.disconnect(Component.translatable("disconnect.quitting"));
            pendingConnection = null;
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$onRightClick(CallbackInfo callback) {
        if (ClientSessions.use((Minecraft) (Object) this)) {
            rightClickDelay = 4;
            callback.cancel();
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void fasterCreative$updateTransfer(CallbackInfo callback) {
        Minecraft client = (Minecraft) (Object) this;
        if (ChildProcess.backgroundClient()) {
            BackgroundWorld.tick(client);
        } else {
            ClientSessions.tick(client);
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void fasterCreative$close(CallbackInfo callback) {
        if (!ChildProcess.backgroundClient()) ClientPreload.shutdown();
        ClientSessions.shutdown();
    }
}
