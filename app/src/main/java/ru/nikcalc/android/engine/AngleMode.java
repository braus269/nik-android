package ru.nikcalc.android.engine;

public enum AngleMode {
    DEG("Градусы", "deg"),
    RAD("Радианы", "rad"),
    GRAD("Грады", "grad");

    public final String displayName;
    public final String key;

    AngleMode(String displayName, String key) {
        this.displayName = displayName;
        this.key = key;
    }

    public static AngleMode fromKey(String key) {
        if (key == null) return DEG;
        for (AngleMode m : values()) {
            if (m.key.equalsIgnoreCase(key) || m.name().equalsIgnoreCase(key)) return m;
        }
        return DEG;
    }
}
