package dev.micron;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;

public final class StorageOracle {
    private static final int SIZE = 4096;
    private static final int[] out = new int[SIZE+1];

    private static void check(boolean yes, String name) {
        if (!yes) throw new AssertionError(name);
    }

    private static void illegal(Runnable run) {
        try { run.run(); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Missing bounds check");
    }

    private static int compare(SimpleBitStorage original) {
        var reference = original.copy();
        BitStorage candidate = TileStorage.compact(original);
        int bytes = candidate instanceof TileStorage c ? c.encodedBytes() : 0;
        int mask = (1 << reference.getBits()) - 1;
        check(candidate.getBits() == reference.getBits() && candidate.getSize() == SIZE, "metadata");
        Arrays.fill(out, -1);
        candidate.unpack(out);
        check(out[SIZE] == -1, "unpack length");
        for (int i = 0; i < SIZE; i++) {
            int id = reference.get(i);
            check(candidate.get(i) == id && out[i] == id, "block");
        }
        int[] cursor = {0};
        candidate.getAll(id -> check(out[cursor[0]++] == id, "getAll"));
        check(cursor[0] == SIZE, "getAll length");
        if (candidate instanceof TileStorage tile) {
            check(tile.packetWords(true).length == reference.getRaw().length, "packet size");
            check(Arrays.equals(tile.packetWords(false), reference.getRaw()), "packet bytes");
            check(tile.encodedBytes() == bytes, "read expanded storage");
        }
        BitStorage a = candidate.copy(), b = candidate.copy();
        a.set(4095, out[4095] ^ mask);
        check(candidate.get(4095) == out[4095] && a.get(4095) == (out[4095] ^ mask), "copy isolation");
        check(b.getAndSet(63, mask ^ out[63]) == out[63], "old id");
        check(b.get(63) == (mask ^ out[63]) && candidate.get(63) == out[63], "write isolation");
        long[] words = candidate.getRaw();
        check(Arrays.equals(words, reference.getRaw()), "raw bytes");
        check(words == candidate.getRaw(), "array identity");
        words[0] ^= mask;
        check(candidate.get(0) == (out[0] ^ mask), "live array");
        candidate.set(0, out[0]);
        check(Arrays.equals(words, reference.getRaw()), "restored");
        check(Arrays.equals(candidate.copy().getRaw(), reference.getRaw()), "expanded copy");
        return bytes;
    }

    private static int tileIndex(int t, int p) {
        int x = ((t & 3) << 2) | (p & 3);
        int z = (t & 12) | ((p >>> 2) & 3);
        int y = ((t >>> 2) & 12) | (p >>> 4);
        return (y << 8) | (z << 4) | x;
    }

    private static int maskCases() {
        int trials = 0;
        var singles = new SimpleBitStorage(4, SIZE);
        for (int t = 0; t < 64; t++) {
            for (int p = 0; p < 64; p++) singles.set(tileIndex(t, p), p == t ? 14 : 15);
        }
        check(compare(singles) == 129, "inline exception at every possible position");
        trials++;

        // All 256 subsets of the eight mask bytes, including the highest bit of the
        // very last tile. Use high IDs to exercise signed byte reads and partial codes.
        for (int alternatives = 1; alternatives <= 5; alternatives++) {
            for (int batch = 0; batch < 4; batch++) {
                var input = new SimpleBitStorage(8, SIZE);
                for (int t = 0; t < 64; t++) {
                    int groups = (batch << 6) | t;
                    int exception = 0;
                    for (int p = 0; p < 64; p++) {
                        boolean active = (groups & (1 << (p >>> 3))) != 0;
                        int value = active && (p & 7) >= 7 - (t & 3)
                            ? 254 - (exception++ % alternatives) : 255;
                        input.set(tileIndex(t, p), value);
                    }
                }
                check(compare(input) > 0, "grouped mask");
                trials++;
            }
        }
        return trials;
    }

    private static int stress() {
        Random random = new Random(1729);
        int trials = maskCases();
        for (int bits = 4; bits <= 8; bits++) {
            int range = 1 << bits;
            for (int k = 0; k < 96; k++) {
                var input = new SimpleBitStorage(bits, SIZE);
                int symbols = Math.min(range, 1 + k % 35);
                for (int i = 0; i < SIZE; i++) {
                    int value = switch (k % 6) {
                        case 0 -> range-1;
                        case 1 -> random.nextInt(10) == 0 ? random.nextInt(range) : 0;
                        case 2 -> random.nextInt(symbols);
                        case 3 -> random.nextInt(range);
                        case 4 -> i < 1024 ? random.nextInt(range) : range-2;
                        default -> (i & 3) == 3 && (i & 0x330) == 0x330 ? random.nextInt(range) : 0;
                    };
                    input.set(i, value);
                }
                int bytes = compare(input);
                if (k % 6 == 3) check(bytes == 0, "entropy fallback");
                if (k % 6 == 0) check(bytes == 129, "uniform tiles");
                trials++;
            }
            var c = TileStorage.compact(new SimpleBitStorage(bits, SIZE));
            illegal(() -> c.get(-1));
            illegal(() -> c.get(SIZE));
            illegal(() -> c.set(0, range));
            illegal(() -> c.getAndSet(-1, 0));
            if (64 % bits != 0) {
                for (int pos : new int[]{0, 1, (SIZE-1)/(64/bits)}) {
                    var dirty = new SimpleBitStorage(bits, SIZE);
                    dirty.getRaw()[pos] |= Long.MIN_VALUE;
                    check(TileStorage.compact(dirty) == dirty, "nonzero padding");
                }
            }
        }
        for (var skip : new SimpleBitStorage[]{new SimpleBitStorage(4, 64),
            new SimpleBitStorage(3, SIZE), new SimpleBitStorage(15, SIZE)}) {
            check(TileStorage.compact(skip) == skip, "unsupported storage");
        }
        return trials;
    }

    public static void main(String[] args) throws Exception {
        int synthetic = stress(), sections = 0, compacted = 0;
        if (args.length == 0) {
            System.out.println("Synthetic scenarios passed: " + synthetic);
            return;
        }
        long before = 0, after = 0;
        Path path = Path.of(args[0]);
        long size = Files.size(path), offset = 0;
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            while (offset < size) {
                int n = in.readUnsignedShort();
                check(n > 1 && n <= 256, "palette");
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(n-1));
                var source = new SimpleBitStorage(bits, SIZE);
                long[] raw = source.getRaw();
                for (int j = 0; j < raw.length; j++) raw[j] = in.readLong();
                int bytes = compare(source);
                if (bytes > 0) compacted++;
                sections++;
                offset += 2 + raw.length * 8L;
                before += raw.length * 8L;
                after += bytes > 0 ? bytes : raw.length * 8L;
            }
        }
        check(sections > 0 && compacted > 0 && offset == size, "fixture");
        String report = """
            {"sections":%d,"encoded":%d,"cells":%d,"synthetic":%d,"raw_bytes":%d,"stored_bytes":%d}
            """.formatted(sections, compacted, sections * (long)SIZE, synthetic, before, after);
        System.out.println(report);
        Files.writeString(Path.of(args[1]), report);
    }
}
