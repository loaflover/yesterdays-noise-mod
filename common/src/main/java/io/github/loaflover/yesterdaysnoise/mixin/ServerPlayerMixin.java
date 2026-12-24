package io.github.loaflover.yesterdaysnoise.mixin;

import io.github.loaflover.yesterdaysnoise.YesterdaysNoise;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Same as for clicks, for the sound of a chest closing. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "doCloseContainer", at = @At("HEAD"))
    private void yesterdaysNoise$begin(CallbackInfo ci) {
        YesterdaysNoise.act((ServerPlayer) (Object) this);
    }

    @Inject(method = "doCloseContainer", at = @At("RETURN"))
    private void yesterdaysNoise$end(CallbackInfo ci) {
        YesterdaysNoise.act(null);
    }
}
