package dev.micron;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.util.Arrays;

/** A row is exactly one long: the sixteen 4-bit light levels along X. */
final class LightRows {
    static final int RAW = 2048;
    private static final int PREFIX = 32, RUNS = PREFIX + 4;
    private static final VarHandle LONG = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);
    private static final ThreadLocal<LightRows> LOCAL = ThreadLocal.withInitial(LightRows::new);
    private final byte[] buffer = new byte[RAW];
    private final short[] slots = new short[512];

    static byte[] encode(byte[] input, SharedBytes pool) {
        return LOCAL.get().pack(input, pool);
    }

    private byte[] pack(byte[] input, SharedBytes pool) {
        Arrays.fill(slots, (short)0);
        int end = RUNS, dictionary = RAW, hash = 1;
        long previous = 0;
        for (int group = 0; group < 4; group++) {
            long changes = 0;
            // Number of changes strictly before this group. The first row always has ID 0.
            buffer[PREFIX + group] = (byte)Math.max(0, end - RUNS - 1);
            for (int bit = 0; bit < 64; bit++) {
                int row = group * 64 + bit;
                long word = (long)LONG.get(input, row * 8);
                if (row != 0) {
                    if (word == previous) continue;
                    changes |= 1L << bit;
                }
                previous = word;
                long mixed = word * 0x9e3779b97f4a7c15L;
                int slot = (int)(mixed >>> 55);
                hash = 31 * hash + (int)(mixed >>> 32) + row;
                int id;
                // A collision can only add probes. The complete 64-bit row is the key.
                while ((id = slots[slot]) != 0 && (long)LONG.get(buffer, RAW - id * 8) != word) {
                    slot = (slot + 1) & 511;
                }
                if (id == 0) {
                    dictionary -= 8;
                    if (end >= dictionary) return null;
                    LONG.set(buffer, dictionary, word);
                    slots[slot] = (short)(id = (RAW - dictionary) >>> 3);
                }
                if (end >= dictionary) return null;
                buffer[end++] = (byte)(id - 1);
            }
            LONG.set(buffer, group * 8, changes);
        }
        // A full-length array always denotes an ordinary vanilla layer.
        if (end >= dictionary) return null;
        System.arraycopy(buffer, dictionary, buffer, end, RAW - dictionary);
        return pool.internPrefix(buffer, end + RAW - dictionary, hash);
    }

    static int get(byte[] bytes, int i) {
        int at = i >> 1;
        if (bytes.length != RAW) {
            if ((i & ~4095) != 0) throw new ArrayIndexOutOfBoundsException(at);
            int row = i >>> 4, group = row >>> 6;
            long changes = (long)LONG.get(bytes, group * 8);
            // Inclusive rank. Java masks the shift to six bits, including at row 63.
            int run = (bytes[PREFIX + group] & 255) + Long.bitCount(changes << ~row);
            at = bytes.length - 8 - ((bytes[RUNS + run] & 255) << 3) + (at & 7);
        }
        return (bytes[at] >>> ((i & 1) * 4)) & 15;
    }

    static byte[] unpack(byte[] bytes) {
        if (bytes.length == RAW) return bytes.clone();
        byte[] out = new byte[RAW];
        int run = RUNS;
        long word = (long)LONG.get(bytes, bytes.length - 8);
        for (int group = 0; group < 4; group++) {
            long changes = (long)LONG.get(bytes, group * 8);
            for (int bit = 0; bit < 64; bit++, changes >>>= 1) {
                if ((changes & 1) != 0) {
                    int id = bytes[++run] & 255;
                    word = (long)LONG.get(bytes, bytes.length - 8 - id * 8);
                }
                LONG.set(out, (group * 64 + bit) * 8, word);
            }
        }
        return out;
    }

    private LightRows() {}
}
