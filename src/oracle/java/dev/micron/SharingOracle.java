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
        check(light.get(0, 0, 0) == (raw[0] & 15), "live array");
        check(Arrays.equals(sibling.getData(), bytes), "sibling after write");
        var untouched = SharedLight.snapshot(new DataLayer(bytes.clone()), false);
        sibling.getData()[0] ^= 15;
        check(untouched.get(0, 0, 0) == (bytes[0] & 15), "escaped array");
        for (int value : new int[]{0, 7, 15}) {
            var fill = SharedLight.snapshot(new DataLayer(bytes.clone()), false);
            fill.fill(value);
            vanilla.fill(value);
            check(fill.isDefinitelyFilledWith(value) && fill.isEmpty() == vanilla.isEmpty(), "fill");
            check(fill.copy().isDefinitelyFilledWith(value), "copy filled layer");
            check(Arrays.equals(fill.getData(), vanilla.getData()), "fill data");
        }
    }

    private static void synthetic() {
        var pool = new SharedBytes(3);
        byte[] a = {0, 31}, b = {1, 0};
        check(Arrays.hashCode(a) == Arrays.hashCode(b), "collision fixture");
        check(pool.intern(a, false) == a && pool.intern(b, false) == b, "hash collision");
        check(pool.intern(a.clone(), true) == a && pool.intern(b.clone(), true) == b, "reuse");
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
        var random = new Random(17);
        for (int i = 0; i < 16; i++) {
            byte[] bytes = new byte[2048];
            if (i > 0) random.nextBytes(bytes);
            compare(bytes);
        }
    }

    public static void main(String[] args) throws Exception {
        synthetic();
        if (args.length < 2) return;
        var pool = new SharedBytes(13);
        var unique = new IdentityHashMap<byte[], Boolean>();
        int layers = 0;
        try (var stream = new BufferedInputStream(Files.newInputStream(Path.of(args[0])))) {
            byte[] data = new byte[2048];
            for (;;) {
                int n = stream.readNBytes(data, 0, data.length);
                if (n == 0) break;
                check(n == data.length, "truncated light corpus");
                compare(data);
                unique.put(pool.intern(data, true), true);
                layers++;
            }
        }
        check(layers > 0, "empty corpus");
        String result = """
            {"layers":%d,"values":%d,"mismatches":0,"raw_bytes":%d,"unique_arrays":%d,"pooled_bytes":%d}
            """.formatted(layers, 4096L * layers, layers * 2048L, unique.size(), unique.size() * 2048L);
        Files.writeString(Path.of(args[1]), result);
        System.out.println(result);
    }
}
