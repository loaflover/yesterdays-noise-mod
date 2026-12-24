package io.github.loaflover.yesterdaysnoise;

import java.util.List;
import java.util.UUID;
import net.minecraft.sounds.SoundSource;

/** A short run of sounds one player made in one place, with the real gaps between them. */
public record Phrase(UUID owner, String dimension, long day, boolean old, List<Note> notes) {
    public record Note(int delay, double x, double y, double z, String sound, SoundSource source, float volume, float pitch) {
    }

    public Note first() {
        return notes.get(0);
    }

    Phrase asOld() {
        return new Phrase(owner, dimension, day, true, notes);
    }

    /** How many different sorts of action it holds. The most varied runs make the best old memories. */
    int variety() {
        return (int) notes.stream().map(n -> Kind.of(n.sound())).distinct().count();
    }

    /** Worth keeping: something recognisable, or enough footsteps to sound like walking. */
    static boolean worthKeeping(List<Note> notes) {
        int steps = 0;
        for (Note n : notes) {
            if (Kind.of(n.sound()) != Kind.STEP) return true;
            steps++;
        }
        return steps >= 4;
    }
}
