package dev.micron;

public final class Compatibility {
    public static final boolean ENABLED = !disabled("");

    public static boolean disabled(String feature) {
        return Boolean.getBoolean("micron.disable" + feature);
    }

    private Compatibility() {}
}
