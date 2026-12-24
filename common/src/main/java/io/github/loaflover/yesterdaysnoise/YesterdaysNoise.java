package io.github.loaflover.yesterdaysnoise;

import com.mojang.brigadier.CommandDispatcher;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Remembers the sounds players cause by day and plays short runs of them back the next night. The world itself is never changed. */
public final class YesterdaysNoise {
    public static final Logger LOG = LoggerFactory.getLogger("Yesterday's Noise");
    private static final int BLOCK_BREAK_EVENT = 2001;
    private static final int DAY = 24000;
    private static final int NIGHT_START = 12500;
    private static final int NIGHT_END = 23500;
    private static final int SAVE_EVERY = 6000;
    private static final double HEARING = 16;
    /** How long a run carries on after being noticed, so turning around catches a glimpse of it. */
    private static final int GLIMPSE = 15;
    /** How long the last opened thing stays open. */
    private static final int LINGER = 40;

    private static final class Listener {
        long night = -1;
        int played;
        long next;
        final Set<Phrase> heard = Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private static final class Replay {
        Phrase phrase;
        long start;
        int index;
        boolean forced;
        /** Carries on even while watched. */
        boolean bold;
        long end = Long.MAX_VALUE;
        final Illusions illusions = new Illusions();
    }

    private static Path configFile;
    private static Config config = new Config();
    private static Memory memory = new Memory();
    private static Path file;
    private static long lastDay;
    /** The player whose click or menu close is being handled, for sounds the game does not credit to anyone. */
    private static ServerPlayer acting;
    private static final Map<UUID, Listener> listeners = new HashMap<>();
    private static final List<Replay> replays = new ArrayList<>();

    private YesterdaysNoise() {
    }

    public static void init(Path configDir) {
        configFile = configDir.resolve("yesterdays_noise.properties");
    }

    public static void started(MinecraftServer server) {
        config = Config.load(configFile);
        memory = new Memory();
        file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("yesterdays_noise.bin");
        memory.load(file);
        lastDay = Long.MIN_VALUE;
        listeners.clear();
        replays.clear();
        acting = null;
    }

    public static void stopping(MinecraftServer server) {
        if (file == null) return;
        for (Replay r : replays) r.illusions.end(server);
        memory.closeAll();
        memory.save(file);
        file = null;
        listeners.clear();
        replays.clear();
        acting = null;
    }

    public static void act(ServerPlayer player) {
        acting = player;
    }

    // ---- remembering ----

    public static void heard(MinecraftServer server, Player except, double x, double y, double z,
                             ResourceKey<Level> dimension, Packet<?> packet) {
        if (file == null || !server.isSameThread()) return;
        Player who = except != null ? except : acting;
        if (who == null || who.isSpectator() || who.isInvisible()) return;
        ServerLevel level = server.getLevel(dimension);
        if (level == null || who.level() != level || level.dimensionType().hasFixedTime()) return;
        long time = Math.floorMod(level.getDayTime(), (long) DAY);
        if (time >= NIGHT_START && time < NIGHT_END) return;

        Holder<SoundEvent> sound;
        SoundSource source;
        float volume;
        float pitch;
        if (packet instanceof ClientboundSoundPacket p) {
            sound = p.getSound();
            source = p.getSource();
            volume = p.getVolume();
            pitch = p.getPitch();
        } else if (packet instanceof ClientboundSoundEntityPacket p) {
            sound = p.getSound();
            source = p.getSource();
            volume = p.getVolume();
            pitch = p.getPitch();
        } else if (packet instanceof ClientboundLevelEventPacket p && p.getType() == BLOCK_BREAK_EVENT) {
            // Breaking a block is sent as an effect, not a sound; keep only the sound the client would make from it.
            SoundType type = Block.stateById(p.getData()).getSoundType();
            sound = Holder.direct(type.getBreakSound());
            source = SoundSource.BLOCKS;
            volume = (type.getVolume() + 1) / 2;
            pitch = type.getPitch() * 0.8F;
            x += 0.5;
            y += 0.5;
            z += 0.5;
        } else {
            return;
        }
        if (source != SoundSource.BLOCKS && source != SoundSource.PLAYERS) return;
        ResourceLocation id = sound.value().getLocation();
        if (!config.wants(Kind.of(id.getPath()))) return;
        memory.add(who.getUUID(), dimension.location().toString(), Math.floorDiv(level.getDayTime(), (long) DAY),
                level.getGameTime(), x, y, z, id.toString(), source, volume, pitch);
    }

    // ---- replaying ----

    public static void tick(MinecraftServer server) {
        if (file == null) return;
        int t = server.getTickCount();
        if (!replays.isEmpty()) playNotes(server);
        if (t % 20 == 0) {
            memory.closeQuiet(server.overworld().getGameTime());
            long today = Math.floorDiv(server.overworld().getDayTime(), (long) DAY);
            if (today != lastDay) {
                lastDay = today;
                memory.forget(today, config.keepDays);
            }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) consider(p);
        }
        if (t % SAVE_EVERY == 0) {
            memory.save(file);
            listeners.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        }
    }

    private static void consider(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        if (level.dimensionType().hasFixedTime()) return;
        long time = Math.floorMod(level.getDayTime(), (long) DAY);
        if (time < NIGHT_START || time >= NIGHT_END) return;
        long night = Math.floorDiv(level.getDayTime(), (long) DAY);
        long now = level.getGameTime();
        Listener l = listeners.computeIfAbsent(player.getUUID(), k -> new Listener());
        if (l.night != night) {
            l.night = night;
            l.played = 0;
            l.heard.clear();
            // The first one comes sooner, because many players go to bed soon after dark.
            l.next = now + wait(player.getRandom()) / 2;
            return;
        }
        if (now < l.next || l.played >= config.maxPerNight || player.isSpectator()) return;
        l.next = now + wait(player.getRandom());
        boolean bold = player.getRandom().nextDouble() < config.boldChance;
        Phrase phrase = null;
        if (player.getRandom().nextDouble() < config.oldMemoryChance) {
            phrase = pick(player, l, true, Long.MIN_VALUE, night - config.oldMemoryDays, bold);
        }
        if (phrase == null) phrase = pick(player, l, false, night - config.keepDays, night - config.delayDays, bold);
        if (phrase == null) return;
        l.played++;
        l.heard.add(phrase);
        start(phrase, now, false, bold);
    }

    private static int wait(RandomSource random) {
        return 20 * (config.minSecondsBetween + random.nextInt(config.maxSecondsBetween - config.minSecondsBetween + 1));
    }

    private static void start(Phrase phrase, long now, boolean forced, boolean bold) {
        Replay r = new Replay();
        r.phrase = phrase;
        r.start = now;
        r.forced = forced;
        r.bold = bold;
        replays.add(r);
    }

    /** A random run that starts nearby and out of sight. Recognisable actions are likelier than plain walking. */
    private static Phrase pick(ServerPlayer player, Listener listener, boolean old, long oldestDay, long newestDay, boolean bold) {
        String dimension = player.level().dimension().location().toString();
        Phrase chosen = null;
        int total = 0;
        for (Deque<Phrase> q : memory.all()) {
            for (Phrase p : q) {
                if (p.old() != old || p.day() > newestDay || p.day() < oldestDay || listener.heard.contains(p)) continue;
                if (!p.dimension().equals(dimension) || !config.hearOtherPlayers && !p.owner().equals(player.getUUID())) continue;
                Vec3 at = new Vec3(p.first().x(), p.first().y(), p.first().z());
                double d = player.getEyePosition().distanceTo(at);
                if (d < config.minDistance || d > config.maxDistance || playing(p) || !bold && seen(player, at)) continue;
                int weight = p.notes().stream().allMatch(n -> Kind.of(n.sound()) == Kind.STEP) ? 1 : 4;
                total += weight;
                if (player.getRandom().nextInt(total) < weight) chosen = p;
            }
        }
        return chosen;
    }

    private static boolean playing(Phrase phrase) {
        for (Replay r : replays) if (r.phrase == phrase) return true;
        return false;
    }

    private static boolean tooClose(ServerPlayer player, Vec3 at) {
        return player.getEyePosition().distanceTo(at) < config.minDistance;
    }

    private static boolean seen(ServerPlayer player, Vec3 at) {
        Vec3 eye = player.getEyePosition();
        Vec3 to = at.subtract(eye);
        if (!config.stopWhenSeen || player.getLookAngle().dot(to.normalize()) < 0.6) return false;
        HitResult hit = player.level().clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(at) < 2;
    }

    private static void playNotes(MinecraftServer server) {
        for (Iterator<Replay> it = replays.iterator(); it.hasNext(); ) {
            Replay r = it.next();
            ServerLevel level = null;
            for (ServerLevel l : server.getAllLevels()) {
                if (l.dimension().location().toString().equals(r.phrase.dimension())) level = l;
            }
            if (level == null) {
                r.illusions.end(server);
                it.remove();
                continue;
            }
            long passed = level.getGameTime() - r.start;
            List<Phrase.Note> notes = r.phrase.notes();
            Phrase.Note at = notes.get(Math.max(0, r.index - 1));
            if (!r.forced) {
                Vec3 spot = new Vec3(at.x(), at.y(), at.z());
                for (ServerPlayer p : level.players()) {
                    if (p.isSpectator()) continue;
                    if (tooClose(p, spot) || r.illusions.nearby(p, config.minDistance)) r.end = 0;
                    else if (!r.bold && r.end == Long.MAX_VALUE && seen(p, spot) && spot.distanceTo(p.getEyePosition()) < 32) r.end = passed + GLIMPSE;
                }
            }
            while (passed < r.end && r.index < notes.size() && notes.get(r.index).delay() <= passed) {
                play(level, r, notes.get(r.index++));
                if (r.index == notes.size()) r.end = Math.min(r.end, passed + LINGER);
            }
            // A clock that went backwards must not leave a replay hanging.
            if (passed >= r.end || passed < 0) {
                r.illusions.end(server);
                it.remove();
            }
        }
    }

    private static void play(ServerLevel level, Replay replay, Phrase.Note note) {
        ResourceLocation id = ResourceLocation.tryParse(note.sound());
        if (id == null) return;
        Vec3 at = new Vec3(note.x(), note.y(), note.z());
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.getEyePosition().distanceToSqr(at) > HEARING * HEARING || p.isSpectator()) continue;
            if (!config.hearOtherPlayers && !replay.phrase.owner().equals(p.getUUID())) continue;
            near.add(p);
        }
        Holder<SoundEvent> sound = BuiltInRegistries.SOUND_EVENT.getHolder(ResourceKey.create(Registries.SOUND_EVENT, id))
                .<Holder<SoundEvent>>map(h -> h).orElseGet(() -> Holder.direct(SoundEvent.createVariableRangeEvent(id)));
        // Footsteps are recorded very quietly; without a floor they would be lost at this distance.
        float volume = (float) (Math.max(note.volume(), 0.35F) * config.volume);
        Packet<?> packet = new ClientboundSoundPacket(sound, note.source(), at.x, at.y, at.z, volume, note.pitch(), level.getRandom().nextLong());
        // Sent straight to the listeners, so a replay is never recorded again.
        for (ServerPlayer p : near) p.connection.send(packet);
        if (config.animations) replay.illusions.show(level, at, id.getPath(), near, replay.forced ? 0 : config.minDistance);
        if (config.footstepDust && id.getPath().endsWith(".step")) Illusions.dust(level, at, near);
    }

    // ---- command ----

    public static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("yesterday").requires(s -> s.hasPermission(2))
                .then(Commands.literal("replay").executes(c -> replayNow(c.getSource())))
                .then(Commands.literal("status").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal("Remembering " + memory.noteCount() + " sounds in "
                            + memory.phraseCount() + " runs, " + memory.oldCount() + " of them old memories."), false);
                    return memory.phraseCount();
                }))
                .then(Commands.literal("clear").executes(c -> {
                    for (Replay r : replays) r.illusions.end(c.getSource().getServer());
                    memory.clear();
                    replays.clear();
                    listeners.clear();
                    c.getSource().sendSuccess(() -> Component.literal("Forgot every sound."), true);
                    return 1;
                })));
    }

    /** Plays the newest remembered run nearby right away, whatever the time. For testing and for videos. */
    private static int replayNow(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        memory.closeAll();
        Phrase best = null;
        double bestDistance = 0;
        for (Deque<Phrase> q : memory.all()) {
            for (Phrase p : q) {
                double d = source.getPosition().distanceToSqr(p.first().x(), p.first().y(), p.first().z());
                // One player's runs are in the order they were made. Between players of the same day, the nearest one wins.
                boolean better = best == null || p.day() > best.day()
                        || p.day() == best.day() && (p.owner().equals(best.owner()) || d < bestDistance);
                if (better && d < HEARING * HEARING && p.dimension().equals(level.dimension().location().toString()) && !playing(p)) {
                    best = p;
                    bestDistance = d;
                }
            }
        }
        if (best == null) {
            source.sendFailure(Component.literal("Nothing remembered within 16 blocks."));
            return 0;
        }
        start(best, level.getGameTime(), true, true);
        int count = best.notes().size();
        source.sendSuccess(() -> Component.literal("Replaying " + count + " sounds."), false);
        return count;
    }
}
