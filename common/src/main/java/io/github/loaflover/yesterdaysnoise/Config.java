package io.github.loaflover.yesterdaysnoise;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Plain properties file. Missing or invalid values fall back to the default and the file is rewritten. */
public final class Config {
    public int minSecondsBetween = 40;
    public int maxSecondsBetween = 150;
    public int maxPerNight = 12;
    public int delayDays = 1;
    public int keepDays = 3;
    public double volume = 1.0;
    public double minDistance = 5;
    public double maxDistance = 14;
    public boolean stopWhenSeen = true;
    public double boldChance = 0.1;
    public boolean animations = true;
    public boolean footstepDust = true;
    public double oldMemoryChance = 0.04;
    public int oldMemoryDays = 14;
    public boolean hearOtherPlayers = true;
    public boolean footsteps = true;
    public boolean breaking = true;
    public boolean placing = true;
    public boolean doors = true;
    public boolean containers = true;
    public boolean eating = true;
    public boolean combat = false;
    public boolean other = true;

    private final List<String> lines = new ArrayList<>();
    private Properties in;

    public static Config load(Path file) {
        Config c = new Config();
        c.in = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                c.in.load(r);
            } catch (IOException | IllegalArgumentException e) {
                YesterdaysNoise.LOG.warn("Could not read {}, using defaults", file, e);
                c.in.clear();
            }
        }
        c.lines.add("# Yesterday's Noise. Restart the world or server after changing this file.");
        c.lines.add("");
        c.minSecondsBetween = c.num("minSecondsBetween", c.minSecondsBetween, 5, 3600, "Shortest wait between replays, for each player");
        c.maxSecondsBetween = c.num("maxSecondsBetween", c.maxSecondsBetween, 5, 7200, "Longest wait between replays, for each player");
        c.maxSecondsBetween = Math.max(c.maxSecondsBetween, c.minSecondsBetween);
        c.maxPerNight = c.num("maxPerNight", c.maxPerNight, 0, 1000, "Most replays one player can get in a night. 0 turns the mod off");
        c.delayDays = c.num("delayDays", c.delayDays, 0, 30, "How many days old a sound must be. 1 = yesterday, 0 = also earlier today");
        c.keepDays = c.num("keepDays", c.keepDays, 1, 60, "Sounds older than this many days are forgotten, apart from a few kept as old memories");
        c.keepDays = Math.max(c.keepDays, c.delayDays);
        c.volume = c.num("volume", c.volume, 0, 4, "Loudness compared with the original sound");
        c.minDistance = c.num("minDistance", c.minDistance, 0, 16, "Never play closer to a player than this many blocks");
        c.maxDistance = c.num("maxDistance", c.maxDistance, 1, 16, "Only pick sounds that start within this many blocks (most sounds cannot be heard beyond 16)");
        c.maxDistance = Math.max(c.maxDistance, c.minDistance);
        c.stopWhenSeen = c.flag("stopWhenSeen", c.stopWhenSeen, "Stop shortly after a player looks at the spot the sound comes from");
        c.boldChance = c.num("boldChance", c.boldChance, 0, 1, "Share of replays that carry on even while a player is watching (0 to 1)");
        c.animations = c.flag("animations", c.animations, "Show chests, doors, gates, levers and so on moving. Only players' screens change, never the real blocks");
        c.footstepDust = c.flag("footstepDust", c.footstepDust, "Show a little dust under replayed footsteps");
        c.oldMemoryChance = c.num("oldMemoryChance", c.oldMemoryChance, 0, 1, "Share of replays that use a much older memory instead (0 to 1)");
        c.oldMemoryDays = c.num("oldMemoryDays", c.oldMemoryDays, 1, 10000, "How many days old those memories must be");
        c.hearOtherPlayers = c.flag("hearOtherPlayers", c.hearOtherPlayers, "Players can also hear what other players did yesterday");
        c.footsteps = c.flag("footsteps", c.footsteps, "Which sounds to remember:");
        c.breaking = c.flag("breaking", c.breaking, null);
        c.placing = c.flag("placing", c.placing, null);
        c.doors = c.flag("doors", c.doors, "doors, trapdoors, gates, buttons, levers");
        c.containers = c.flag("containers", c.containers, "chests, barrels, shulker boxes");
        c.eating = c.flag("eating", c.eating, null);
        c.combat = c.flag("combat", c.combat, "attacks, damage and deaths");
        c.other = c.flag("other", c.other, "anything else a player causes, including sounds from other mods");
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            Files.write(file, c.lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            YesterdaysNoise.LOG.warn("Could not write {}", file, e);
        }
        c.in = null;
        return c;
    }

    private int num(String key, int def, int min, int max, String help) {
        return (int) Math.round(num(key, def, min, max, help, true));
    }

    private double num(String key, double def, double min, double max, String help) {
        return num(key, def, min, max, help, false);
    }

    private double num(String key, double def, double min, double max, String help, boolean whole) {
        double v = def;
        String s = in.getProperty(key);
        if (s != null) {
            try {
                v = Double.parseDouble(s.trim());
                if (Double.isNaN(v)) v = def;
            } catch (NumberFormatException e) {
                YesterdaysNoise.LOG.warn("Config: {} is not a number, using {}", key, def);
            }
        }
        v = Math.min(max, Math.max(min, v));
        put(key, whole ? Long.toString(Math.round(v)) : Double.toString(v), help);
        return v;
    }

    private boolean flag(String key, boolean def, String help) {
        String s = in.getProperty(key);
        boolean v = s == null ? def : s.trim().equalsIgnoreCase("true") || (def && !s.trim().equalsIgnoreCase("false"));
        put(key, Boolean.toString(v), help);
        return v;
    }

    private void put(String key, String value, String help) {
        if (help != null) lines.add("# " + help);
        lines.add(key + "=" + value);
    }

    public boolean wants(Kind kind) {
        return switch (kind) {
            case STEP -> footsteps;
            case BREAK -> breaking;
            case PLACE -> placing;
            case DOOR -> doors;
            case CONTAINER -> containers;
            case EAT -> eating;
            case COMBAT -> combat;
            case OTHER -> other;
        };
    }
}
