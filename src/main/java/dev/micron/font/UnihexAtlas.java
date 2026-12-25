package dev.micron.font;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Arrays;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;

public final class UnihexAtlas {
    private static final int PAGE_BITS = 8;
    private static final int PAGE_SIZE = 1 << PAGE_BITS;
    private static final int PAGE_MASK = PAGE_SIZE - 1;
    private static final int DICTIONARY = 4;
    private static final int EXPLICIT_BOUNDS = 31;

    private final int[] pages;
    private final byte[] slab;
    private final int count;

    private UnihexAtlas(int[] pages, byte[] slab, int count) {
        this.pages = pages;
        this.slab = slab;
        this.count = count;
    }

    public static UnihexAtlas compact(CodepointMap<UnihexProvider.Glyph> map) {
        if (map == null) return null;
        var builder = new Builder();
        map.forEach(builder::measure);
        if (builder.failed) return null;
        builder.prepare();
        map.forEach(builder::add);
        return builder.failed ? null : builder.finish();
    }

    private static int u16(byte[] bytes, int p) {
        return (bytes[p] & 255) | ((bytes[p + 1] & 255) << 8);
    }

    private static void put16(byte[] bytes, int p, int v) {
        bytes[p] = (byte)v;
        bytes[p + 1] = (byte)(v >>> 8);
    }

    public UnihexProvider.Glyph get(int codePoint) {
        int pageIdx = codePoint >>> PAGE_BITS;
        if (pageIdx >= pages.length) return null;
        int base = pages[pageIdx];
        if (base == 0) return null;
        byte[] data = slab;
        int relative = u16(data, base + ((codePoint & PAGE_MASK) << 1));
        if (relative == 0) return null;
        int p = base + relative;
        int flags = data[p++] & 255;
        int kind = flags & 3;
        int bounds = flags >>> 3;
        int left, right;
        if (bounds == EXPLICIT_BOUNDS) {
            left = data[p++];
            right = data[p++];
        } else {
            left = bounds >>> 3;
            right = ((kind + 1) << 3) - 1 - (bounds & 7);
        }
        int rowMask = u16(data, p);
        p += 2;
        int shortRows = 0;
        if ((flags & DICTIONARY) != 0) {
            shortRows = u16(data, p);
            p += 2;
        }
        return new UnihexProvider.Glyph(new CompactLineData(data, p, rowMask, shortRows, kind), left, right);
    }

    public IntSet supportedGlyphs() {
        var set = new IntOpenHashSet(count);
        for (int p = 0; p < pages.length; p++) {
            int page = pages[p];
            if (page == 0) continue;
            for (int i = 0; i < PAGE_SIZE; i++) {
                if (u16(slab, page + (i << 1)) != 0) set.add((p << PAGE_BITS) | i);
            }
        }
        return set;
    }

    private static final class CompactLineData implements UnihexProvider.LineData {
        private final byte[] slab;
        private final int rowsOff;
        private final int rowMask;
        private final int shortRows;
        private final int kind;

        CompactLineData(byte[] slab, int rowsOff, int rowMask, int shortRows, int kind) {
            this.slab = slab;
            this.rowsOff = rowsOff;
            this.rowMask = rowMask;
            this.shortRows = shortRows;
            this.kind = kind;
        }

        @Override public int bitWidth() {
            return (kind + 1) << 3;
        }

        @Override public int line(int y) {
            if ((y & ~15) != 0) return 0;
            int bit = 1 << y;
            if ((rowMask & bit) == 0) return 0;
            int idx = Integer.bitCount(rowMask & (bit - 1));
            byte[] d = slab;
            return switch (kind) {
                case 0 -> (d[rowsOff + idx] & 255) << 24;
                case 1 -> {
                    // Each preceding dictionary hit replaces a two-byte word with a one-byte index.
                    int k = rowsOff + (idx << 1) - Integer.bitCount(shortRows & (bit - 1));
                    if ((shortRows & bit) != 0) k = (d[k] & 255) << 1;
                    yield u16(d, k) << 16;
                }
                default -> {
                    int k = rowsOff + (idx << 2);
                    yield u16(d, k) | (u16(d, k + 2) << 16);
                }
            };
        }
    }

    private static final class Builder {
        private final int[] pages = new int[(Character.MAX_CODE_POINT + 1) >>> PAGE_BITS];
        private final int[] rows = new int[16];
        private int[] ranks;
        private byte[] slab;
        private int capacity, pos, maxPage = -1, count;
        boolean failed;

        void measure(int codePoint, UnihexProvider.Glyph glyph) {
            if (failed || glyph == null) return;
            var data = glyph.contents();
            int width = data.bitWidth();
            if (!Character.isValidCodePoint(codePoint) || width < 8 || width > 32 || (width & 7) != 0
                    || (byte)glyph.left() != glyph.left() || (byte)glyph.right() != glyph.right()) {
                failed = true;
                return;
            }
            int page = codePoint >>> PAGE_BITS;
            if (pages[page] == 0) {
                pages[page] = -1;
                capacity += PAGE_SIZE * 2;
                maxPage = Math.max(page, maxPage);
            }
            count++;
            // Upper bound includes the optional bounds and all rows, even when a font is sparse.
            capacity += 5 + (width <= 16 ? width * 2 : 64);
            if (width == 16) {
                if (ranks == null) ranks = new int[65536];
                for (int y = 0; y < 16; y++) {
                    int row = data.line(y) >>> 16;
                    if (row != 0) ranks[row]++;
                }
            }
        }

        void prepare() {
            // Reserve offset zero for absent pages. The dictionary, if used, lives in the slab prefix.
            pos = ranks == null ? 1 : 512;
            slab = new byte[capacity + pos];
            if (ranks == null) return;
            int distinct = 0;
            for (int n : ranks) if (n > 0) distinct++;
            long[] order = new long[distinct];
            int i = 0;
            for (int word = 1; word < ranks.length; word++) {
                if (ranks[word] != 0) order[i++] = ((long)ranks[word] << 16) | word;
            }
            Arrays.sort(order);
            Arrays.fill(ranks, -1);
            for (int index = 0; index < Math.min(256, distinct); index++) {
                int word = (int)order[distinct - 1 - index] & 65535;
                ranks[word] = index;
                put16(slab, index << 1, word);
            }
        }

        void add(int codePoint, UnihexProvider.Glyph glyph) {
            if (failed || glyph == null) return;
            int page = codePoint >>> PAGE_BITS;
            int base = pages[page];
            if (base < 0) {
                pages[page] = base = pos;
                pos += PAGE_SIZE * 2;
            }
            // CodepointMap iterates page by page. Even 256 maximum-size records fit in 16 bits.
            if (pos - base > 65535) { failed = true; return; }
            put16(slab, base + ((codePoint & PAGE_MASK) << 1), pos - base);
            var data = glyph.contents();
            int kind = (data.bitWidth() >>> 3) - 1;
            int rowMask = 0, shortRows = 0;
            for (int y = 0; y < 16; y++) {
                int v = rows[y] = data.line(y);
                if (v == 0) continue;
                if ((kind == 0 && (v & 0x00FFFFFF) != 0) || (kind == 1 && (v & 0xFFFF) != 0)) {
                    failed = true;
                    return;
                }
                rowMask |= 1 << y;
                if (kind == 1 && ranks[v >>> 16] >= 0) shortRows |= 1 << y;
            }
            // A second 16-bit mask pays for itself only after the third one-byte saving.
            if (Integer.bitCount(shortRows) <= 2) shortRows = 0;
            int left = glyph.left(), right = glyph.right();
            int inset = data.bitWidth() - 1 - right;
            int bounds = (left & ~3) == 0 && (inset & ~7) == 0 ? (left << 3) | inset : EXPLICIT_BOUNDS;
            slab[pos++] = (byte)((bounds << 3) | (shortRows != 0 ? DICTIONARY : 0) | kind);
            if (bounds == EXPLICIT_BOUNDS) {
                slab[pos++] = (byte)left;
                slab[pos++] = (byte)right;
            }
            put16(slab, pos, rowMask);
            pos += 2;
            if (shortRows != 0) {
                put16(slab, pos, shortRows);
                pos += 2;
            }
            for (int y = 0; y < 16; y++) {
                int v = rows[y];
                if (v == 0) continue;
                if ((shortRows & (1 << y)) != 0) {
                    slab[pos++] = (byte)ranks[v >>> 16];
                } else if (kind == 0) {
                    slab[pos++] = (byte)(v >>> 24);
                } else {
                    if (kind != 1) {
                        put16(slab, pos, v);
                        pos += 2;
                    }
                    put16(slab, pos, v >>> 16);
                    pos += 2;
                }
            }
        }

        UnihexAtlas finish() {
            return new UnihexAtlas(Arrays.copyOf(pages, maxPage + 1), Arrays.copyOf(slab, pos), count);
        }
    }
}
