package dev.fastercreative.mixin;

import dev.fastercreative.ChildProcess;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IntegratedServer.class)
abstract class BackgroundIntegratedServerMixin {
    @Inject(method = "getPort", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$workerPort(CallbackInfoReturnable<Integer> callback) {
        if (ChildProcess.backgroundClient()) callback.setReturnValue(ChildProcess.publishedPort());
    }

    @Inject(method = "isPublished", at = @At("HEAD"), cancellable = true)
    private void fasterCreative$workerPublished(CallbackInfoReturnable<Boolean> callback) {
        if (ChildProcess.backgroundClient()) callback.setReturnValue(ChildProcess.publishedPort() > 0);
    }
}
