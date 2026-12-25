package dev.micron;

import net.minecraft.world.level.chunk.DataLayer;

public final class SharedLight extends DataLayer {
    private static final SharedBytes POOL = new SharedBytes(13);
    private static final boolean COMPRESS = !Compatibility.disabled("LightRows");
    // Non-null until the first write or array escape. Only vanilla ever owns mutable data.
    private volatile byte[] shared;

    private SharedLight(byte[] bytes) {
        shared = bytes;
    }

    public static DataLayer snapshot(DataLayer layer, boolean borrowed) {
        if (!SharedBytes.ENABLED || layer == null || layer.getClass() != DataLayer.class
                || layer.isDefinitelyHomogenous()) return layer;
        byte[] raw = layer.getData();
        byte[] packed = COMPRESS ? LightRows.encode(raw, POOL) : null;
        return new SharedLight(packed == null ? POOL.intern(raw, borrowed) : packed);
    }

    @Override public int get(int x, int y, int z) {
        byte[] bytes = shared;
        return bytes == null ? super.get(x, y, z) : LightRows.get(bytes, (y << 8) | (z << 4) | x);
    }

    // Vanilla set() also comes through getData(). Publish the complete array before clearing shared.
    @Override public byte[] getData() {
        return shared == null ? super.getData() : detach();
    }

    private synchronized byte[] detach() {
        byte[] bytes = shared;
        if (bytes == null) return super.getData();
        data = LightRows.unpack(bytes);
        shared = null;
        return data;
    }

    @Override public synchronized void fill(int value) {
        super.fill(value);
        shared = null;
    }

    @Override public DataLayer copy() {
        byte[] bytes = shared;
        return bytes == null ? super.copy() : new SharedLight(bytes);
    }

    // A materialized all-zero layer must still report false for all three predicates.
    @Override public boolean isEmpty() { return shared == null && super.isEmpty(); }
    @Override public boolean isDefinitelyHomogenous() { return shared == null && super.isDefinitelyHomogenous(); }
    @Override public boolean isDefinitelyFilledWith(int value) {
        return shared == null && super.isDefinitelyFilledWith(value);
    }

    // These debug methods bypass the public get(x,y,z) and call DataLayer's private getter.
    @Override public String toString() {
        byte[] bytes = shared;
        return bytes == null ? super.toString() : new DataLayer(LightRows.unpack(bytes)).toString();
    }

    @Override public String layerToString(int layer) {
        byte[] bytes = shared;
        return bytes == null ? super.layerToString(layer) : new DataLayer(LightRows.unpack(bytes)).layerToString(layer);
    }
}
