package io.github.loaflover.yesterdaysnoise.mixin;

import io.github.loaflover.yesterdaysnoise.YesterdaysNoise;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chests do not say who opened them, so note whose click is being handled. */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void yesterdaysNoise$begin(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                       BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        YesterdaysNoise.act(player);
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void yesterdaysNoise$end(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                     BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        YesterdaysNoise.act(null);
    }
}
