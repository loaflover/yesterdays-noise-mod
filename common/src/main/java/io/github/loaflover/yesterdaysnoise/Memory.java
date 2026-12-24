package io.github.loaflover.yesterdaysnoise;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.sounds.SoundSource;

/** Everything remembered, kept in its own file in the world folder so removing the mod is harmless. */
public final class Memory {
    static final int MAX_NOTES_PER_PLAYER = 5000;
    static final int MAX_NOTES_PER_PHRASE = 48;
    static final int MAX_PHRASE_TICKS = 400;
    static final int GAP_TICKS = 60;
    /** Longer silence allowed after something was opened, so looking through a chest does not cut the run in two. */
    static final int OPEN_GAP_TICKS = 300;
    static final int OLD_PER_DAY = 2;
    static final int MAX_OLD_PER_PLAYER = 100;
    private static final int FORMAT = 2;

    private static final class Open {
        String dimension;
        long day;
        long start;
        long last;
        final List<Phrase.Note> notes = new ArrayList<>();

        boolean quiet(long now) {
            String sound = notes.get(notes.size() - 1).sound();
            boolean opened = Kind.of(sound) == Kind.CONTAINER && sound.endsWith("open");
            return now < last || now - last > (opened ? OPEN_GAP_TICKS : GAP_TICKS);
        }
    }

    private final Map<UUID, Deque<Phrase>> phrases = new HashMap<>();
    private final Map<UUID, Integer> noteCounts = new HashMap<>();
    private final Map<UUID, Open> open = new HashMap<>();
    private boolean dirty;

    void add(UUID owner, String dimension, long day, long now, double x, double y, double z, String sound,
             SoundSource source, float volume, float pitch) {
        Open o = open.get(owner);
        if (o != null && (!o.dimension.equals(dimension) || o.day != day || o.quiet(now)
                || now - o.start > MAX_PHRASE_TICKS || o.notes.size() >= MAX_NOTES_PER_PHRASE)) {
            close(owner);
            o = null;
        }
        if (o == null) {
            o = new Open();
            o.dimension = dimension;
            o.day = day;
            o.start = now;
            open.put(owner, o);
        }
        o.last = now;
        o.notes.add(new Phrase.Note((int) (now - o.start), x, y, z, sound, source, volume, pitch));
    }

    void close(UUID owner) {
        Open o = open.remove(owner);
        if (o != null && Phrase.worthKeeping(o.notes)) {
            keep(new Phrase(owner, o.dimension, o.day, false, List.copyOf(o.notes)));
            dirty = true;
        }
    }

    /** Closes runs that went quiet, so they can be found without waiting for the player's next sound. */
    void closeQuiet(long now) {
        for (UUID id : new ArrayList<>(open.keySet())) {
            if (open.get(id).quiet(now)) close(id);
        }
    }

    void closeAll() {
        for (UUID id : new ArrayList<>(open.keySet())) close(id);
    }

    private void keep(Phrase p) {
        Deque<Phrase> q = phrases.computeIfAbsent(p.owner(), k -> new ArrayDeque<>());
        q.addLast(p);
        int count = noteCounts.merge(p.owner(), p.notes().size(), Integer::sum);
        for (Iterator<Phrase> it = q.iterator(); count > MAX_NOTES_PER_PLAYER && it.hasNext(); ) {
            Phrase oldest = it.next();
            if (oldest.old() || oldest == p) continue;
            it.remove();
            count -= oldest.notes().size();
        }
        noteCounts.put(p.owner(), count);
    }

    /** Drops expired runs, but keeps the most varied ones of each day as old memories. */
    void forget(long today, int keepDays) {
        for (Map.Entry<UUID, Deque<Phrase>> e : phrases.entrySet()) {
            Deque<Phrase> q = e.getValue();
            Map<Long, List<Phrase>> expired = new TreeMap<>();
            // A day in the future means the clock was turned back; those would otherwise never expire.
            boolean changed = q.removeIf(p -> p.day() > today);
            for (Phrase p : q) {
                if (!p.old() && p.day() < today - keepDays) expired.computeIfAbsent(p.day(), k -> new ArrayList<>()).add(p);
            }
            for (List<Phrase> day : expired.values()) {
                q.removeAll(day);
                day.stream().filter(p -> p.variety() > 1).sorted(Comparator.comparingInt(Phrase::variety).reversed())
                        .limit(OLD_PER_DAY).forEach(p -> q.addFirst(p.asOld()));
                changed = true;
            }
            long tooMany = q.stream().filter(Phrase::old).count() - MAX_OLD_PER_PLAYER;
            if (tooMany > 0) {
                // Thin them out evenly rather than losing the oldest, which are the best ones.
                List<Phrase> old = new ArrayList<>(q.stream().filter(Phrase::old).toList());
                Collections.shuffle(old);
                q.removeAll(old.subList(0, (int) tooMany));
            }
            if (changed) {
                noteCounts.put(e.getKey(), q.stream().mapToInt(p -> p.notes().size()).sum());
                dirty = true;
            }
        }
        phrases.values().removeIf(Collection::isEmpty);
        noteCounts.keySet().retainAll(phrases.keySet());
    }

    void clear() {
        phrases.clear();
        noteCounts.clear();
        open.clear();
        dirty = true;
    }

    Collection<Deque<Phrase>> all() {
        return phrases.values();
    }

    int phraseCount() {
        return phrases.values().stream().mapToInt(Deque::size).sum();
    }

    int oldCount() {
        return (int) phrases.values().stream().flatMap(Deque::stream).filter(Phrase::old).count();
    }

    int noteCount() {
        return noteCounts.values().stream().mapToInt(Integer::intValue).sum();
    }

    void load(Path file) {
        if (!Files.exists(file)) return;
        int format;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            if ((format = in.readInt()) < 1 || format > FORMAT) throw new IOException("unknown format");
            SoundSource[] sources = SoundSource.values();
            for (int i = in.readInt(); i > 0; i--) {
                UUID owner = new UUID(in.readLong(), in.readLong());
                String dimension = in.readUTF();
                long day = in.readLong();
                boolean old = format >= 2 && in.readBoolean();
                int n = in.readUnsignedByte();
                List<Phrase.Note> notes = new ArrayList<>(n);
                for (int k = 0; k < n; k++) {
                    int delay = in.readUnsignedShort();
                    double x = in.readDouble();
                    double y = in.readDouble();
                    double z = in.readDouble();
                    String sound = in.readUTF();
                    int src = in.readUnsignedByte();
                    float volume = in.readFloat();
                    float pitch = in.readFloat();
                    notes.add(new Phrase.Note(delay, x, y, z, sound, src < sources.length ? sources[src] : SoundSource.BLOCKS, volume, pitch));
                }
                if (!notes.isEmpty()) keep(new Phrase(owner, dimension, day, old, List.copyOf(notes)));
            }
        } catch (IOException | RuntimeException e) {
            YesterdaysNoise.LOG.warn("Could not read {}, starting with an empty memory", file, e);
            clear();
        }
        dirty = false;
    }

    void save(Path file) {
        if (!dirty) return;
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp))))) {
                out.writeInt(FORMAT);
                out.writeInt(phraseCount());
                for (Deque<Phrase> q : phrases.values()) {
                    for (Phrase p : q) {
                        out.writeLong(p.owner().getMostSignificantBits());
                        out.writeLong(p.owner().getLeastSignificantBits());
                        out.writeUTF(p.dimension());
                        out.writeLong(p.day());
                        out.writeBoolean(p.old());
                        out.writeByte(p.notes().size());
                        for (Phrase.Note n : p.notes()) {
                            out.writeShort(n.delay());
                            out.writeDouble(n.x());
                            out.writeDouble(n.y());
                            out.writeDouble(n.z());
                            out.writeUTF(n.sound());
                            out.writeByte(n.source().ordinal());
                            out.writeFloat(n.volume());
                            out.writeFloat(n.pitch());
                        }
                    }
                }
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException e) {
            YesterdaysNoise.LOG.warn("Could not save {}", file, e);
        }
    }
}
