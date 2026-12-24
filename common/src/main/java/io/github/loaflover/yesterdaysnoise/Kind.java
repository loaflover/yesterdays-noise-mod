package io.github.loaflover.yesterdaysnoise;

/** What sort of action made a sound, worked out from its name so sounds from other mods work too. */
public enum Kind {
    STEP, BREAK, PLACE, DOOR, CONTAINER, EAT, COMBAT, OTHER;

    public static Kind of(String path) {
        if (path.endsWith(".step") || path.endsWith(".fall")) return STEP;
        if (path.endsWith(".break")) return BREAK;
        if (path.endsWith(".place")) return PLACE;
        if (path.contains("chest") || path.contains("barrel") || path.contains("shulker_box")) return CONTAINER;
        if (path.contains("door") || path.contains("gate") || path.contains("button") || path.contains("lever")) return DOOR;
        if (path.contains(".eat") || path.contains(".drink") || path.contains("burp")) return EAT;
        if (path.contains("attack") || path.contains("hurt") || path.contains("death")) return COMBAT;
        return OTHER;
    }
}
