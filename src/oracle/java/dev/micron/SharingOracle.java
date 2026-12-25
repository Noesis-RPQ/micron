package dev.micron;

import java.io.BufferedInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Random;
import net.minecraft.world.level.chunk.DataLayer;

public final class SharingOracle {
    private static void check(boolean ok, String where) {
        if (!ok) throw new AssertionError(where);
    }

    private static void compare(byte[] bytes) {
        var vanilla = new DataLayer(bytes.clone());
        var source = new DataLayer(bytes.clone());
        var light = SharedLight.snapshot(source, true);
        var sibling = SharedLight.snapshot(new DataLayer(bytes.clone()), false);
        check(light instanceof SharedLight && sibling instanceof SharedLight, "missing optimization");
        source.getData()[0] ^= 0x55;
        for (int i = 0; i < 4096; i++) {
            int x = i & 15, y = i >>> 8, z = (i >>> 4) & 15;
            int ref = vanilla.get(x, y, z);
            check(light.get(x, y, z) == ref && sibling.get(x, y, z) == ref, "light value");
        }
        check(!light.isEmpty() && !light.isDefinitelyHomogenous(), "materialized empty layer");
        check(!light.isDefinitelyFilledWith(bytes[0] & 15), "materialized constant");
        var copy = light.copy();
        copy.getData()[2047] ^= 15;
        check(light.get(14, 15, 15) == vanilla.get(14, 15, 15), "copy");
        for (int x : new int[]{0, 1, 14, 15}) {
            int v = vanilla.get(x, 15, 15) ^ 15;
            light.set(x, 15, 15, v);
            vanilla.set(x, 15, 15, v);
        }
        byte[] raw = light.getData();
        check(Arrays.equals(vanilla.getData(), raw) && raw == light.getData(), "write");
        raw[0] ^= 0x33;
        check(light.get(0,0,0) == (raw[0] & 15), "live array");
        check(Arrays.equals(sibling.getData(), bytes), "sibling after write");
        var untouched = SharedLight.snapshot(new DataLayer(bytes.clone()), false);
        sibling.getData()[0] ^= 15;
        check(untouched.get(0,0,0) == (bytes[0] & 15), "escaped array");
        for (int value : new int[]{0, 7, 15}) {
            var fill = SharedLight.snapshot(new DataLayer(bytes.clone()), false);
            fill.fill(value);
            vanilla.fill(value);
            check(fill.isDefinitelyFilledWith(value) && fill.isEmpty() == vanilla.isEmpty(), "fill");
            check(fill.copy().isDefinitelyFilledWith(value), "copy filled layer");
            check(Arrays.equals(fill.getData(), vanilla.getData()), "fill data");
        }
    }

    private static void rowBoundaries() {
        var random = new Random(254);
        var pool = new SharedBytes(8);
        byte[] input = new byte[2048];
        for (int period : new int[]{1, 2, 3, 7, 16, 31, 32, 63, 64, 65, 127, 128, 192, 255}) {
            for (int i = 0; i < 256; i++) {
                Arrays.fill(input, i * 8, i * 8 + 8, (byte)(((i / period) & 15) * 73));
            }
            byte[] code = LightRows.encode(input, pool);
            check(code != null && Arrays.equals(LightRows.unpack(code), input), "row run " + period);
            compare(input);
            var vanilla = new DataLayer(input.clone());
            DataLayer light = SharedLight.snapshot(vanilla, true);
            check(vanilla.toString().equals(light.toString()), "debug view");
            check(vanilla.layerToString(7).equals(light.layerToString(7)), "layer debug view");
            var clone = light.copy();
            light.fill(13);
            check(light.get(5, 7, 9) == 13 && Arrays.equals(clone.getData(), input), "fill after copy");
        }
        // 36 header bytes + 220 distinct rows * 8 + R runs. A 2048-byte
        // representation must always mean raw data, including on an exact tie.
        for (int runs = 251; runs <= 253; runs++) {
            for (int row = 0; row < 256; row++)
                Arrays.fill(input, row * 8, row * 8 + 8, (byte)(Math.min(row, runs - 1) % 220));
            byte[] code = LightRows.encode(input, pool);
            if (runs == 251) check(code != null && code.length == 2047, "last compressed length");
            else check(code == null, "raw length sentinel");
            compare(input);
        }
        // High dictionary IDs, frequent changes and the transition to raw storage.
        for (int size = 1; size <= 256; size++) {
            random.nextBytes(input);
            for (int row = size; row < 256; row++)
                System.arraycopy(input, (row % size) * 8, input, row * 8, 8);
            byte[] code = LightRows.encode(input, pool);
            if (code != null) check(Arrays.equals(LightRows.unpack(code), input), "row dictionary " + size);
            if (size == 256) check(code == null, "incompressible light");
            compare(input);
        }
    }

    private static void synthetic() {
        rowBoundaries();
        var pool = new SharedBytes(3);
        byte[] a = {0,31}, b = {1,0};
        check(Arrays.hashCode(a) == Arrays.hashCode(b), "collision fixture");
        check(pool.intern(a, false) == a && pool.intern(b, false) == b, "hash collision");
        check(pool.intern(a.clone(), true) == a && pool.intern(b.clone(), true) == b, "reuse");
        byte[] scratch = {7, 8, 9, 10};
        byte[] prefix = pool.internPrefix(scratch, 2, 42);
        byte[] longer = pool.internPrefix(scratch, 3, 42);
        scratch[0] = 0;
        check(prefix[0] == 7 && longer[0] == 7 && longer.length == 3, "borrowed prefix");
        check(pool.internPrefix(scratch, 2, 42) != prefix, "prefix hash collision");
        for (int i = 0; i < 256; i++) {
            byte[] input = {(byte)i};
            byte[] result = pool.intern(input, true);
            input[0]++;
            check(result[0] == (byte)i, "borrowed or saturated");
        }
        for (DataLayer special : new DataLayer[]{null, new DataLayer(), new DataLayer(15),
                new DataLayer(new byte[2048]) {}}) {
            check(SharedLight.snapshot(special, true) == special, "fallback");
        }
        var random = new Random(173);
        byte[] buffer = new byte[2048];
        for (int i = 0; i < 128; i++) {
            if (i < 16) Arrays.fill(buffer, (byte)(17*i));
            else random.nextBytes(buffer);
            compare(buffer);
        }
    }

    public static void main(String[] args) throws Exception {
        synthetic();
        if (args.length == 0) return;
        int layers = 0, packed = 0;
        long stored = 0;
        // Keep both populations strongly reachable for the same bounded weak-cache replay.
        var before = new SharedBytes(13);
        var after = new SharedBytes(13);
        var oldArrays = new IdentityHashMap<byte[], Boolean>();
        var newArrays = new IdentityHashMap<byte[], Boolean>();
        try (var stream = new BufferedInputStream(Files.newInputStream(Path.of(args[0])))) {
            byte[] data = new byte[2048];
            for (;;) {
                int n = stream.readNBytes(data, 0, data.length);
                if (n == 0) break;
                check(n == data.length, "truncated light corpus");
                compare(data);
                byte[] code = LightRows.encode(data, after);
                if (code != null) {
                    check(Arrays.equals(LightRows.unpack(code), data), "light bytes");
                    packed++;
                }
                stored += code == null ? data.length : code.length;
                oldArrays.put(before.intern(data, true), true);
                newArrays.put(code == null ? after.intern(data, true) : code, true);
                layers++;
            }
        }
        check(layers > 0, "empty corpus");
        long pooled = newArrays.keySet().stream().mapToLong(a -> a.length).sum();
        long aligned = newArrays.keySet().stream().mapToLong(a -> (16L + a.length + 7) & ~7L).sum();
        String result = """
            {"layers":%d,"values":%d,"mismatches":0,"packed":%d,"raw_bytes":%d,"stored_bytes":%d,
             "before_arrays":%d,"after_arrays":%d,"before_pool_bytes":%d,"after_pool_bytes":%d,
             "before_aligned_bytes":%d,"after_aligned_bytes":%d}
            """.formatted(layers, 4096L * layers, packed, layers * 2048L, stored, oldArrays.size(),
                newArrays.size(), oldArrays.size() * 2048L, pooled, oldArrays.size() * 2064L, aligned);
        Files.writeString(Path.of(args[1]), result);
        System.out.println(result);
    }
}
