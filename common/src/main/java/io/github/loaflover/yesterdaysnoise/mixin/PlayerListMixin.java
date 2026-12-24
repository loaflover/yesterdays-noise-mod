package io.github.loaflover.yesterdaysnoise.mixin;

import io.github.loaflover.yesterdaysnoise.YesterdaysNoise;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every world sound the server sends goes through here, along with the player who caused it. */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "broadcast", at = @At("HEAD"))
    private void yesterdaysNoise$remember(Player except, double x, double y, double z, double radius,
                                          ResourceKey<Level> dimension, Packet<?> packet, CallbackInfo ci) {
        YesterdaysNoise.heard(server, except, x, y, z, dimension, packet);
    }
}
