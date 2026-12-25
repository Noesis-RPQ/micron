package dev.micron;

import net.minecraft.world.level.chunk.DataLayer;

public final class SharedLight extends DataLayer {
    private static final SharedBytes POOL = new SharedBytes(13);
    private volatile boolean shared = true;

    private SharedLight(byte[] bytes) {
        super(bytes);
    }

    public static DataLayer snapshot(DataLayer layer, boolean borrowed) {
        if (!SharedBytes.ENABLED || layer == null || layer.getClass() != DataLayer.class
                || layer.isDefinitelyHomogenous()) return layer;
        return new SharedLight(POOL.intern(layer.getData(), borrowed));
    }

    // set() uses getData(), copy() clones data, fill() discards it.
    @Override public byte[] getData() {
        if (shared) detach();
        return super.getData();
    }

    private synchronized void detach() {
        if (!shared) return;
        if (data != null) data = data.clone();
        shared = false;
    }
}
