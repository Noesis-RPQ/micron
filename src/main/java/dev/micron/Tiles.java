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
    private static final VarHandle SHORT = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.LITTLE_ENDIAN);
    private static final ThreadLocal<Tiles> LOCAL = ThreadLocal.withInitial(Tiles::new);
    private final byte[] buf = new byte[SIZE];
    private final int[] ids = new int[64], palette = new int[64], rank = new int[256];
    private final long[] positions = new long[256];

    // Directory: top nibble = kind, low 12 bits = offset (packed arrays never reach 4096).
    // 0 = constant, 1..3 = full mask, 4..6 = byte-sparse mask (0..2 bits per exception),
    // 7..9 = dense palette (2..4 bits per cell), 10 = literal exceptions, 11 = raw.
    // 12..15 use all 14 low bits for a single exception at p with two 4-bit IDs.
    private static final int COMPACT = 4, DENSE = 7, SPARSE = 10, RAW = 11, SINGLE = 12;

    static byte[] encode(SimpleBitStorage source) {
        long[] raw = source.getRaw();
        int bits = source.getBits(), per = 64 / bits;
        // There is no canonical value for unused bits on a modded wire.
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
                long seen = positions[id];
                if (seen == 0) {
                    rank[id] = n;
                    palette[n++] = id;
                }
                positions[id] = seen | (1L << p);
                int frequency = Long.bitCount(positions[id]);
                if (frequency > peak) {
                    common = id;
                    peak = frequency;
                }
            }
            long mask = ~positions[common];
            for (int j = 0; j < n; j++) positions[palette[j]] = 0;
            if (n == 1) {
                SHORT.set(buf, 2*t, (short)common);
                continue;
            }
            int r = 64 - peak;
            if (r == 1 && (palette[0] | palette[1]) < 16) {
                int alt = palette[0] ^ palette[1] ^ common;
                int entry = (SINGLE << 12) | (Long.numberOfTrailingZeros(mask) << 8) | (alt << 4) | common;
                SHORT.set(buf, 2*t, (short)entry);
                continue;
            }

            int w = 32 - Integer.numberOfLeadingZeros(n - 1);
            int dense = (1 << w) + 8*w;
            int sparse = 9 + r;
            int best = Math.min(64, Math.min(dense, sparse));
            int tag = best == 64 ? RAW : best == dense ? 5 + w : SPARSE;
            int occupied = 0;
            if (n <= 5) {
                // Set each byte's high bit iff it is nonzero, without carries between bytes.
                long low = 0x7f7f7f7f7f7f7f7fL;
                occupied = (int)Long.compress(((mask & low) + low) | mask, ~low);
                int groups = Integer.bitCount(occupied);
                int width = n == 2 ? 0 : n == 3 ? 1 : 2;
                int cost = 1 + (1 << width) + Math.min(8, 1 + groups) + ((r * width + 7) >>> 3);
                if (cost < best || n == 2) {
                    best = cost;
                    tag = (groups < 7 ? COMPACT : 1) + width;
                }
            }
            if (end + best + 1 > limit) return null;
            SHORT.set(buf, 2*t, (short)((tag << 12) | end));
            if (tag < DENSE) {
                int width = tag >= COMPACT ? tag - COMPACT : tag - 1;
                buf[end++] = (byte)common;
                int k = 0;
                for (int j = 0; j < n; j++) {
                    int id = palette[j];
                    if (id == common) continue;
                    rank[id] = k++;
                    buf[end++] = (byte)id;
                }
                if (k < (1 << width)) buf[end++] = 0; // Three exceptions use a four-entry palette.
                if (tag >= COMPACT) {
                    buf[end++] = (byte)occupied;
                    for (int m = occupied; m != 0; m &= m - 1)
                        buf[end++] = (byte)(mask >>> (Integer.numberOfTrailingZeros(m) << 3));
                } else {
                    MASK.set(buf, end, mask);
                    end += 8;
                }
                if (width != 0) {
                    int codes = 0, used = 0;
                    for (long m = mask; m != 0; m &= m - 1) {
                        codes |= rank[ids[Long.numberOfTrailingZeros(m)]] << used;
                        used += width;
                        if (used == 8) {
                            buf[end++] = (byte)codes;
                            codes = used = 0;
                        }
                    }
                    if (used != 0) buf[end++] = (byte)codes;
                }
            } else if (tag == RAW) {
                for (int id : ids) buf[end++] = (byte)id;
            } else if (tag == SPARSE) {
                buf[end++] = (byte)common;
                MASK.set(buf, end, mask);
                end += 8;
                for (long m = mask; m != 0; m &= m - 1)
                    buf[end++] = (byte)ids[Long.numberOfTrailingZeros(m)];
            } else {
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
        buf[end] = 0; // One trailing byte for an unaligned 16-bit code read.
        return Arrays.copyOf(buf, end + 1);
    }

    private static int entry(byte[] data, int i) {
        int t = ((i >>> 1) & 6) | ((i >>> 3) & 24) | ((i >>> 5) & 96);
        return (short)SHORT.get(data, t) & 65535;
    }

    static int get(byte[] data, int i) {
        int entry = entry(data, i), tag = entry >>> 12;
        if (tag == 0) return entry;
        int p = (i & 3) | ((i >>> 2) & 12) | ((i >>> 4) & 48);
        if (tag >= SINGLE) return (entry >>> (p == ((entry >>> 8) & 63) ? 4 : 0)) & 15;
        int a = entry & 4095;
        if (tag == 1) return data[a + ((data[a + 2 + (p >>> 3)] >>> (p & 7)) & 1)] & 255;
        return tag >= DENSE ? getDense(data, a, tag, p) : getMasked(data, a, tag, p);
    }

    private static int getDense(byte[] data, int a, int tag, int p) {
        if (tag == RAW) return data[a + p] & 255;
        if (tag == SPARSE) {
            long mask = (long)MASK.get(data, a + 1);
            long bit = 1L << p;
            return ((mask & bit) == 0 ? data[a] : data[a + 9 + Long.bitCount(mask & (bit - 1))]) & 255;
        }
        int w = tag - 5, bit = p * w;
        int codes = (short)SHORT.get(data, a + (1 << w) + (bit >>> 3)) & 65535;
        return data[a + ((codes >>> (bit & 7)) & ((1 << w) - 1))] & 255;
    }

    private static int getMasked(byte[] data, int a, int tag, int p) {
        if (tag == COMPACT) {
            int group = p >>> 3;
            int occupied = data[a + 2] & 255;
            int rank = Integer.bitCount(occupied & ((1 << group) - 1));
            // The guard byte also makes the read past the last active group safe.
            int bit = (data[a + 3 + rank] >>> (p & 7)) & (occupied >>> group) & 1;
            return data[a + bit] & 255;
        }
        int width = tag >= COMPACT ? tag - COMPACT : tag - 1;
        int start = a + 1 + (1 << width);
        int codes = start + 8;
        long mask;
        if (tag >= COMPACT) {
            int groups = data[start] & 255, group = 1 << (p >>> 3);
            int present = (groups >>> (p >>> 3)) & 1;
            p = (Integer.bitCount(groups & (group - 1)) << 3) | (p & 7);
            int size = Integer.bitCount(groups);
            codes = start + 1 + size;
            // Only the last 'size' bytes survive. The directory always provides enough prefix.
            // An absent group contributes zero even if its rank selects a later group.
            mask = ((long)MASK.get(data, codes - 8) >>> ((8 - size) << 3)) & -(long)present;
        } else {
            mask = (long)MASK.get(data, start);
        }
        long bit = 1L << p;
        if ((mask & bit) == 0) return data[a] & 255;
        int pos = Long.bitCount(mask & (bit - 1)) * width;
        int code = (data[codes + (pos >>> 3)] >>> (pos & 7)) & ((1 << width) - 1);
        return data[a + 1 + code] & 255;
    }

    // One reusable buffer per decoding thread. Consumers finish synchronously, without callbacks.
    private static final ThreadLocal<int[]> ROWS = ThreadLocal.withInitial(() -> new int[SIZE / 4]);

    private static int rowOffset(int row) {
        return ((row & 3) << 2) | ((row & 12) << 4);
    }

    private static void fillTile(int[] rows, int base, int value) {
        for (int y = 0; y < 256; y += 64) {
            rows[base + y] = rows[base + y + 4] = rows[base + y + 8] = rows[base + y + 12] = value;
        }
    }

    private static void put(int[] rows, int base, int p, int value) {
        int k = base + rowOffset(p >>> 2);
        int shift = (p & 3) << 3;
        rows[k] = (rows[k] & ~(255 << shift)) | (value << shift);
    }

    // Decode all 16 rows of a tile before reading the next directory entry. Each mask
    // and palette is visited once. Array elements are groups of four little-endian X IDs.
    static int[] unpackRows(byte[] data) {
        int[] rows = ROWS.get();
        for (int t = 0; t < 64; t++) {
            int entry = (short)SHORT.get(data, 2*t) & 65535;
            int tag = entry >>> 12, a = entry & 4095;
            int base = expand(t);
            if (tag == 0) {
                fillTile(rows, base, entry * 0x01010101);
            } else if (tag >= SINGLE) {
                fillTile(rows, base, (entry & 15) * 0x01010101);
                put(rows, base, (entry >>> 8) & 63, (entry >>> 4) & 15);
            } else if (tag == RAW) {
                for (int j = 0; j < 16; j++) rows[base + rowOffset(j)] = (int)ROW.get(data, a + 4*j);
            } else if (tag == SPARSE) {
                fillTile(rows, base, (data[a] & 255) * 0x01010101);
                long mask = (long)MASK.get(data, a + 1);
                int k = a + 9;
                for (; mask != 0; mask &= mask - 1)
                    put(rows, base, Long.numberOfTrailingZeros(mask), data[k++] & 255);
            } else if (tag >= DENSE) {
                int w = tag - 5, mask = (1 << w) - 1;
                for (int j = 0; j < 16; j++) {
                    int bit = 4*j*w;
                    int codes = ((short)SHORT.get(data, a + (1 << w) + (bit >>> 3)) & 65535) >>> (bit & 7);
                    rows[base + rowOffset(j)] = (data[a + (codes & mask)] & 255)
                        | ((data[a + ((codes >>> w) & mask)] & 255) << 8)
                        | ((data[a + ((codes >>> (2*w)) & mask)] & 255) << 16)
                        | (data[a + ((codes >>> (3*w)) & mask)] << 24);
                }
            } else {
                int width = tag >= COMPACT ? tag - COMPACT : tag - 1;
                int start = a + 1 + (1 << width);
                long mask;
                int codes;
                if (tag >= COMPACT) {
                    int groups = data[start] & 255;
                    codes = start + 1;
                    mask = 0;
                    for (; groups != 0; groups &= groups - 1)
                        mask |= (data[codes++] & 255L) << (Integer.numberOfTrailingZeros(groups) << 3);
                } else {
                    mask = (long)MASK.get(data, start);
                    codes = start + 8;
                }
                int common = (data[a] & 255) * 0x01010101;
                if (width == 0) {
                    int delta = common ^ ((data[a + 1] & 255) * 0x01010101);
                    for (int j = 0; j < 16; j++) {
                        int exceptions = (int)(mask >>> (4*j)) & 15;
                        int lanes = ((exceptions * 0x00204081) & 0x01010101) * 255;
                        rows[base + rowOffset(j)] = common ^ (delta & lanes);
                    }
                } else {
                    fillTile(rows, base, common);
                    int codeMask = (1 << width) - 1;
                    for (int pos = 0; mask != 0; mask &= mask - 1, pos += width) {
                        int code = (data[codes + (pos >>> 3)] >>> (pos & 7)) & codeMask;
                        put(rows, base, Long.numberOfTrailingZeros(mask), data[a + 1 + code] & 255);
                    }
                }
            }
        }
        return rows;
    }

    private Tiles() {}
}
