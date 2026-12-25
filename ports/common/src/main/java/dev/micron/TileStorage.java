package dev.micron;

import java.util.function.IntConsumer;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;

public class TileStorage implements BitStorage {
    private static final StorageAdapter.Factory FACTORY = StorageAdapter.create();
    private static final SharedBytes POOL = SharedBytes.ENABLED ? new SharedBytes(14) : null;
    private final int bits;
    // Shared immutable bytes, or one private vanilla backing store.
    private volatile Object state;

    TileStorage(int bits, byte[] bytes) {
        this.bits = bits;
        this.state = bytes;
    }

    public static BitStorage compact(BitStorage storage) {
        if (FACTORY == null || storage.getClass() != SimpleBitStorage.class || storage.getSize() != Tiles.SIZE
                || storage.getBits() < 4 || storage.getBits() > 8) return storage;
        byte[] packed = Tiles.encode((SimpleBitStorage)storage);
        if (packed == null) return storage;
        return FACTORY.make(storage.getBits(), POOL == null ? packed : POOL.intern(packed, false));
    }

    private synchronized SimpleBitStorage expand() {
        if (state instanceof SimpleBitStorage raw) return raw;
        byte[] data = (byte[])state;
        var raw = new SimpleBitStorage(bits, Tiles.SIZE);
        fill(data, raw.getRaw());
        state = raw;
        return raw;
    }

    // Four byte lanes hold four 4-bit IDs. Collapse their zero high nibbles in parallel.
    private static int nibbles(int lanes) {
        int pairs = (lanes | (lanes >>> 4)) & 0x00ff00ff;
        return (pairs | (pairs >>> 8)) & 0xffff;
    }

    private void fill(byte[] data, long[] out) {
        int[] rows = Tiles.unpackRows(data);
        if (bits == 4) {
            for (int j = 0, i = 0; j < out.length; j++, i += 4) {
                out[j] = nibbles(rows[i]) | ((long)nibbles(rows[i + 1]) << 16)
                    | ((long)nibbles(rows[i + 2]) << 32) | ((long)nibbles(rows[i + 3]) << 48);
            }
            return;
        }
        int per = 64 / bits, used = 0, j = 0;
        long valid = -1L >>> (64 - per * bits);
        long word = 0;
        for (int lanes : rows) {
            int pairs = (lanes & 0x00ff00ff) | (((lanes >>> 8) & 0x00ff00ff) << bits);
            long group = (pairs & 65535) | ((long)(pairs >>> 16) << (bits * 2));
            word |= group << (used * bits);
            used += 4;
            if (used >= per) {
                out[j++] = word & valid;
                used -= per;
                // IDs never straddle words, even when the last bits would fit a partial ID.
                word = used == 0 ? 0 : group >>> ((4 - used) * bits);
            }
        }
        if (used != 0) out[j] = word;
    }

    private static final ThreadLocal<long[][]> PACKET_WORDS = ThreadLocal.withInitial(() -> new long[5][]);

    // Data consumes this array immediately via arraylength or writeFixedSizeLongArray.
    public long[] packetWords(boolean lengthOnly) {
        Object current = state;
        if (current instanceof SimpleBitStorage raw) return raw.getRaw();
        long[][] scratch = PACKET_WORDS.get();
        long[] words = scratch[bits - 4];
        if (words == null) {
            int per = 64 / bits;
            scratch[bits - 4] = words = new long[(Tiles.SIZE + per - 1) / per];
        }
        if (!lengthOnly) fill((byte[])current, words);
        return words;
    }

    final SimpleBitStorage mutable() {
        return state instanceof SimpleBitStorage raw ? raw : expand();
    }

    @Override public int getSize() { return Tiles.SIZE; }
    @Override public int getBits() { return bits; }
    @Override public int getAndSet(int i, int id) { return mutable().getAndSet(i, id); }
    @Override public void set(int i, int id) { mutable().set(i, id); }
    @Override public void fill(int id) { mutable().fill(id); }
    @Override public long[] getRaw() { return mutable().getRaw(); }

    @Override public int get(int i) {
        if (i < 0 || i >= Tiles.SIZE) throw new IllegalArgumentException("Block index " + i);
        Object current = state;
        return current instanceof byte[] data ? Tiles.get(data, i) : ((SimpleBitStorage)current).get(i);
    }

    @Override public void getAll(IntConsumer consumer) {
        for (int i = 0; i < Tiles.SIZE; i++) consumer.accept(get(i));
    }

    @Override public void unpack(int[] out) {
        Object current = state;
        if (current instanceof SimpleBitStorage raw) raw.unpack(out);
        else {
            int i = 0;
            for (int lanes : Tiles.unpackRows((byte[])current)) {
                out[i++] = lanes & 255;
                out[i++] = (lanes >>> 8) & 255;
                out[i++] = (lanes >>> 16) & 255;
                out[i++] = lanes >>> 24;
            }
        }
    }

    @Override public BitStorage copy() {
        Object current = state;
        return current instanceof byte[] data ? FACTORY.make(bits, data) : ((SimpleBitStorage)current).copy();
    }

    int encodedBytes() {
        return state instanceof byte[] data ? data.length : 0;
    }
}
