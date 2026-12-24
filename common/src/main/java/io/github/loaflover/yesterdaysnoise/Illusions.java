package io.github.loaflover.yesterdaysnoise;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * Things that seem to move during a replay. Only packets are sent to nearby players: the server's blocks never
 * change, so nothing can be opened, powered or lost. Everything shown is put back by {@link #end}.
 */
final class Illusions {
    private static final int LID = 1;

    private final Map<BlockPos, Boolean> shown = new HashMap<>();
    private final Set<UUID> watchers = new HashSet<>();
    private ServerLevel level;

    void show(ServerLevel in, Vec3 at, String sound, List<ServerPlayer> near, double minDistance) {
        BlockPos pos = BlockPos.containing(at);
        if (!in.hasChunkAt(pos)) return;
        List<ServerPlayer> to = new ArrayList<>();
        // Up close, a door that only looks open would be something to bump into.
        for (ServerPlayer p : near) if (p.getEyePosition().distanceTo(at) >= minDistance) to.add(p);
        if (to.isEmpty()) return;
        BlockState state = in.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock || state.getBlock() instanceof EnderChestBlock) {
            if (ChestBlockEntity.getOpenCount(in, pos) > 0) return;
            boolean open = sound.endsWith("open");
            if (!open && !sound.endsWith("close")) return;
            remember(in, pos, true, to);
            send(to, new ClientboundBlockEventPacket(pos, state.getBlock(), LID, open ? 1 : 0));
            return;
        }
        BooleanProperty moves = moving(state);
        if (moves == null) return;
        boolean value;
        if (sound.endsWith("open") || sound.endsWith("_on")) value = true;
        else if (sound.endsWith("close") || sound.endsWith("_off")) value = false;
        else if (sound.endsWith("click")) value = !state.getValue(moves);
        else return;
        fake(in, pos, state, moves, value, to);
        if (state.getBlock() instanceof DoorBlock) {
            BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            BlockState half = in.getBlockState(other);
            if (half.is(state.getBlock())) fake(in, other, half, moves, value, to);
        }
    }

    private static BooleanProperty moving(BlockState state) {
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock
                || state.getBlock() instanceof FenceGateBlock || state.getBlock() instanceof BarrelBlock) return BlockStateProperties.OPEN;
        if (state.getBlock() instanceof LeverBlock || state.getBlock() instanceof ButtonBlock) return BlockStateProperties.POWERED;
        return null;
    }

    private void fake(ServerLevel in, BlockPos pos, BlockState state, BooleanProperty property, boolean value, List<ServerPlayer> to) {
        remember(in, pos, false, to);
        send(to, new ClientboundBlockUpdatePacket(pos, state.setValue(property, value)));
    }

    private void remember(ServerLevel in, BlockPos pos, boolean lid, List<ServerPlayer> to) {
        level = in;
        shown.put(pos.immutable(), lid);
        for (ServerPlayer p : to) watchers.add(p.getUUID());
    }

    /** True when a player who was shown something has come up to it. */
    boolean nearby(ServerPlayer player, double distance) {
        if (!watchers.contains(player.getUUID())) return false;
        for (BlockPos pos : shown.keySet()) {
            if (player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) < distance) return true;
        }
        return false;
    }

    /** Shows everyone the real blocks again. */
    void end(MinecraftServer server) {
        for (Iterator<Map.Entry<BlockPos, Boolean>> it = shown.entrySet().iterator(); it.hasNext(); it.remove()) {
            Map.Entry<BlockPos, Boolean> e = it.next();
            BlockPos pos = e.getKey();
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            Packet<?> real = e.getValue()
                    ? new ClientboundBlockEventPacket(pos, state.getBlock(), LID, ChestBlockEntity.getOpenCount(level, pos))
                    : new ClientboundBlockUpdatePacket(pos, state);
            for (UUID id : watchers) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null && p.level() == level) p.connection.send(real);
            }
        }
        watchers.clear();
    }

    static void dust(ServerLevel level, Vec3 at, List<ServerPlayer> near) {
        BlockPos below = BlockPos.containing(at.x, at.y - 0.2, at.z);
        if (!level.hasChunkAt(below)) return;
        BlockState ground = level.getBlockState(below);
        if (ground.isAir()) return;
        for (ServerPlayer p : near) {
            level.sendParticles(p, new BlockParticleOption(ParticleTypes.BLOCK, ground), false, at.x, at.y + 0.05, at.z, 3, 0.12, 0, 0.12, 0.02);
        }
    }

    private static void send(List<ServerPlayer> to, Packet<?> packet) {
        for (ServerPlayer p : to) p.connection.send(packet);
    }
}
