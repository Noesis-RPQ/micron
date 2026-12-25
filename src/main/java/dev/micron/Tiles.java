package dev.micron;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.util.Arrays;
import net.minecraft.util.SimpleBitStorage;

final class Tiles {
    static final int SIZE = 4096;
    private static final int DIRECTORY = 128;
    private static final VarHandle MASK = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);
    private static final VarHandle ROW = MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.LITTLE_ENDIAN);
    private static final ThreadLocal<Tiles> LOCAL = ThreadLocal.withInitial(Tiles::new);
    private final byte[] buf = new byte[SIZE];
    private final int[] ids = new int[64], palette = new int[64], rank = new int[256], count = new int[256];

    static byte[] encode(SimpleBitStorage source) {
        long[] raw = source.getRaw();
        int bits = source.getBits(), per = 64 / bits;
        // Unused trailing bits on a modded wire have no canonical value.
        if (64 % bits != 0) {
            for (int i = 0; i < raw.length - 1; i++) {
                if ((raw[i] >>> (per * bits)) != 0) return null;
            }
        }
        int last = (SIZE - (raw.length - 1) * per) * bits;
        if (last < 64 && (raw[raw.length - 1] >>> last) != 0) return null;
        return LOCAL.get().pack(source, raw.length * 8 - 64);
    }

    private static int expand(int t) {
        return (t & 3) | ((t & 12) << 2) | ((t & 48) << 4);
    }

    private byte[] pack(SimpleBitStorage source, int limit) {
        int end = DIRECTORY;
        for (int t = 0; t < 64; t++) {
            int base = expand(t) << 2;
            int n = 0, common = 0, peak = 0;
            for (int p = 0; p < 64; p++) {
                int id = ids[p] = source.get(base | expand(p));
                if (count[id] == 0) {
                    rank[id] = n;
                    palette[n++] = id;
                }
                if (++count[id] > peak) {
                    common = id;
                    peak = count[id];
                }
            }
            for (int j = 0; j < n; j++) count[palette[j]] = 0;

            // Signed 16-bit entries hold ~constant or a byte offset.
            int entry = n == 1 ? ~common : end;
            buf[2*t] = (byte)entry;
            buf[2*t+1] = (byte)(entry >>> 8);
            if (n == 1) continue;
            int w = 32 - Integer.numberOfLeadingZeros(n - 1);
            int dense = 1 + (1 << w) + 8*w;
            int sparse = 10 + (64 - peak);
            int best = Math.min(65, Math.min(dense, sparse));
            if (end + best + 1 > limit) return null;
            if (best == 65) {
                buf[end++] = 7;
                for (int id : ids) buf[end++] = (byte)id;
            } else if (best == sparse) {
                buf[end++] = 0;
                buf[end++] = (byte)common;
                int maskStart = end;
                end += 8;
                long mask = 0;
                for (int p = 0; p < 64; p++) {
                    if (ids[p] == common) continue;
                    mask |= 1L << p;
                    buf[end++] = (byte)ids[p];
                }
                MASK.set(buf, maskStart, mask);
            } else {
                buf[end++] = (byte)w;
                for (int j = 0; j < n; j++) buf[end+j] = (byte)palette[j];
                Arrays.fill(buf, end + n, end + (1 << w), (byte)0);
                end += 1 << w;
                int bits = 0, used = 0;
                for (int id : ids) {
                    bits |= rank[id] << used;
                    used += w;
                    if (used >= 8) {
                        buf[end++] = (byte)bits;
                        bits >>>= 8;
                        used -= 8;
                    }
                }
            }
        }
        buf[end] = 0;
        return Arrays.copyOf(buf, end + 1);
    }

    static int get(byte[] data, int i) {
        int t = ((i >>> 1) & 6) | ((i >>> 3) & 24) | ((i >>> 5) & 96);
        int a = (data[t] & 255) | (data[t + 1] << 8);
        if (a < 0) return ~a;
        int p = (i & 3) | ((i >>> 2) & 12) | ((i >>> 4) & 48);
        int w = data[a] & 255;
        if (w == 7) return data[a + 1 + p] & 255;
        if (w == 0) {
            long mask = (long)MASK.get(data, a + 2);
            long bit = 1L << p;
            if ((mask & bit) == 0) return data[a + 1] & 255;
            return data[a + 10 + Long.bitCount(mask & (bit - 1))] & 255;
        }
        int bit = p * w, k = a + 1 + (1 << w) + (bit >>> 3);
        int pair = (data[k] & 255) | (data[k + 1] << 8);
        int code = (pair >>> (bit & 7)) & ((1 << w) - 1);
        return data[a + 1 + code] & 255;
    }

    // Four consecutive X coordinates occupy one tile and four little-endian byte lanes.
    static int row(byte[] data, int i) {
        int t = ((i >>> 1) & 6) | ((i >>> 3) & 24) | ((i >>> 5) & 96);
        int a = (data[t] & 255) | (data[t + 1] << 8);
        if (a < 0) return ~a * 0x01010101;
        int p = ((i >>> 2) & 12) | ((i >>> 4) & 48);
        int w = data[a] & 255;
        if (w == 7) return (int)ROW.get(data, a + 1 + p);
        if (w == 0) {
            long mask = (long)MASK.get(data, a + 2);
            int exceptions = ((int)(mask >>> p)) & 15;
            int result = (data[a + 1] & 255) * 0x01010101;
            if (exceptions == 0) return result;
            int k = a + 10 + Long.bitCount(mask & ((1L << p) - 1));
            do {
                int shift = Integer.numberOfTrailingZeros(exceptions) << 3;
                result = (result & ~(255 << shift)) | ((data[k++] & 255) << shift);
                exceptions &= exceptions - 1;
            } while (exceptions != 0);
            return result;
        }
        int bit = p * w, k = a + 1 + (1 << w) + (bit >>> 3);
        int codes = ((data[k] & 255) | ((data[k + 1] & 255) << 8)) >>> (bit & 7);
        if (w == 1) {
            int lanes = (((codes & 15) * 0x00204081) & 0x01010101) * 255;
            int left = (data[a + 1] & 255) * 0x01010101;
            int right = (data[a + 2] & 255) * 0x01010101;
            return left ^ ((left ^ right) & lanes);
        }
        int mask = (1 << w) - 1;
        return (data[a + 1 + (codes & mask)] & 255)
            | ((data[a + 1 + ((codes >>> w) & mask)] & 255) << 8)
            | ((data[a + 1 + ((codes >>> (2*w)) & mask)] & 255) << 16)
            | (data[a + 1 + ((codes >>> (3*w)) & mask)] << 24);
    }

    private Tiles() {}
}
