package fr.zazac1.customloottables.gametest.mixin;

import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.concurrent.Phaser;

/** Test-only ordering fix; never included in the production mod. */
@Mixin(value = ThreadingImpl.class, remap = false)
abstract class ClientGameTestThreadingMixin {
    @Inject(method = "runTestThread", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;start()V"))
    private static void reserveTestPhase(Runnable runner, CallbackInfo callback) {
        ThreadingImpl.PHASER.register();
    }

    @Redirect(method = "lambda$runTestThread$0", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/Phaser;register()I"), require = 1)
    private static int useReservedPhase(Phaser phaser) {
        return phaser.getPhase();
    }
}
