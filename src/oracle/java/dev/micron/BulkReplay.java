package dev.micron;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.util.SimpleBitStorage;

public final class BulkReplay {
    private static volatile long sink;
    private static final int[] ids = new int[Tiles.SIZE];
    private record Sample(int bits, byte[] bytes, TileStorage storage, long[] words) {}

    private static Sample[] read(Path file) throws Exception {
        var list = new ArrayList<Sample>();
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            while (in.available() != 0) {
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(in.readUnsignedShort()-1));
                var source = new SimpleBitStorage(bits, Tiles.SIZE);
                long[] raw = source.getRaw();
                for (int i = 0; i < raw.length; i++) raw[i] = in.readLong();
                byte[] data = Tiles.encode(source);
                if (data == null) continue;
                var s = new Sample(bits, data, new TileStorage(bits, data), new long[raw.length]);
                scalar(s);
                if (!Arrays.equals(raw, s.words) || !Arrays.equals(raw, s.storage.packetWords(false)))
                    throw new AssertionError("wire bytes");
                s.storage.unpack(ids);
                for (int i = 0; i < Tiles.SIZE; i++)
                    if (ids[i] != source.get(i)) throw new AssertionError("row");
                list.add(s);
            }
        }
        return list.toArray(Sample[]::new);
    }

    private static void scalar(Sample s) {
        int per = 64 / s.bits;
        for (int i = 0, j = 0; i < s.words.length; i++) {
            long word = 0;
            for (int p = 0; p < per && j < Tiles.SIZE; p++)
                word |= (long)Tiles.get(s.bytes, j++) << (p * s.bits);
            s.words[i] = word;
        }
    }

    private static long pass(Sample[] input, int variant) {
        long start = System.nanoTime(), sum = 0;
        for (var s : input) {
            if (variant < 2) {
                if (variant == 0) {
                    for (int i = 0; i < Tiles.SIZE; i++) ids[i] = Tiles.get(s.bytes, i);
                } else s.storage.unpack(ids);
                sum += Arrays.hashCode(ids);
            } else {
                if (variant == 2) scalar(s);
                sum += Arrays.hashCode(variant == 2 ? s.words : s.storage.packetWords(false));
            }
        }
        sink = sum;
        return System.nanoTime() - start;
    }

    public static void main(String[] args) throws Exception {
        Sample[] input = read(Path.of(args[0]));
        if (input.length == 0) throw new AssertionError();
        long[][] nanos = new long[4][9];
        for (int i = -4; i < 9; i++) {
            for (int j = 0; j < 4; j++) {
                int variant = (j + i) & 3;
                long elapsed = pass(input, variant);
                if (i >= 0) nanos[variant][i] = elapsed;
            }
        }
        for (var v : nanos) Arrays.sort(v);
        String result = String.format(Locale.ROOT,
            "{\"sections\":%d,\"rounds\":9,\"scalar_unpack_ms\":%.3f,\"row_unpack_ms\":%.3f,\"scalar_packet_ms\":%.3f,\"row_packet_ms\":%.3f}%n",
            input.length,nanos[0][4]/1e6,nanos[1][4]/1e6,nanos[2][4]/1e6,nanos[3][4]/1e6);
        System.out.println(result);
        Files.writeString(Path.of(args[1]), result);
    }
}
