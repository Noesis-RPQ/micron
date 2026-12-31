package dev.micron;

import dev.micron.font.UnihexAtlas;
import dev.micron.geometry.ShapePool;
import dev.micron.render.BidiFast;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import net.minecraft.client.resources.language.FormattedBidiReorder;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ZeroDiff1201 {
    private static class CacheFixture implements StateCachePool.Entry {
        final int light;
        final boolean solid = true, sky = false, large = false, full = true;
        final VoxelShape shape = Shapes.block();
        final boolean[] support = null;
        final VoxelShape[] faces = null;
        long micron$codes;

        CacheFixture(int light) { this.light = light; }
        @Override public int micron$cacheHash() { return 42; }
        @Override public boolean micron$sameCache(StateCachePool.Entry entry) {
            return ((CacheFixture)entry).light == light;
        }
    }

    private static void verifyStateCaches() {
        check(StateCachePool.compatible(CacheFixture.class), "known cache field layout");
        check(!StateCachePool.compatible(Object.class), "missing cache hooks");
        class Extended extends CacheFixture {
            final int extra = 7;
            Extended() { super(0); }
        }
        check(!StateCachePool.compatible(Extended.class), "unknown cache state");
        var pool = new StateCachePool();
        var entries = new CacheFixture[16];
        for (int i = 0; i < entries.length; i++) {
            entries[i] = new CacheFixture(i);
            check(pool.share(entries[i]) == entries[i], "collision or saturated cache");
        }
        for (int i = 0; i < 8; i++)
            check(pool.share(new CacheFixture(i)) == entries[i], "canonical cache under collision");
    }

    static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
    static List<String> collect(FormattedCharSequence seq) {
        var out = new ArrayList<String>();
        seq.accept((idx, style, cp) -> { out.add(cp + "@" + style); return true; });
        return out;
    }
    public static void main(String[] args) {
        verifyStateCaches();
        FormattedText[] ltr = {
            FormattedText.EMPTY,
            FormattedText.of("FPS: 802 (14.4 ms)"),
            FormattedText.of("Привет мир! §aGreen§r §lBold	Tab"),
            Component.literal("Hello ").withStyle(ChatFormatting.GOLD).append(Component.literal("Micron").withStyle(ChatFormatting.GREEN)),
        };
        for (var t : ltr) {
            var fast = BidiFast.tryLtr(t);
            check(fast != null, "expected ltr");
            check(collect(fast).equals(collect(FormattedBidiReorder.reorder(t, false))), "bidi mismatch");
        }
        check(BidiFast.tryLtr(FormattedText.of("مرحبا")) == null, "arabic fallback");

        var rng = new Random(1211);
        var map = new CodepointMap<UnihexProvider.Glyph>(UnihexProvider.Glyph[]::new, UnihexProvider.Glyph[][]::new);
        int[] widths = {8, 16, 24, 32};
        var exp = new HashMap<Integer, UnihexProvider.Glyph>();
        for (int i = 0; i < 1000; i++) {
            int cp = i < 256 ? i : 0x4E00 + i;
            int bw = widths[rng.nextInt(4)];
            int[] rows = new int[16];
            for (int y = 0; y < 16; y++) if (rng.nextInt(4) != 0) rows[y] = switch (bw) {
                case 8 -> rng.nextInt() & 0xFF000000;
                case 16 -> rng.nextInt() & 0xFFFF0000;
                default -> rng.nextInt();
            };
            UnihexProvider.LineData ld = new UnihexProvider.LineData() {
                public int line(int y) { return rows[y]; }
                public int bitWidth() { return bw; }
            };
            int dims = ld.calculateWidth();
            var g = new UnihexProvider.Glyph(ld, UnihexProvider.Dimensions.left(dims), UnihexProvider.Dimensions.right(dims));
            map.put(cp, g); exp.put(cp, g);
        }
        UnihexAtlas atlas = UnihexAtlas.compact(map);
        check(atlas != null && atlas.supportedGlyphs().equals(map.keySet()), "unihex keys");
        for (var e : exp.entrySet()) {
            var got = atlas.get(e.getKey());
            check(got != null && got.left() == e.getValue().left() && got.right() == e.getValue().right(), "unihex dims");
            for (int y = 0; y < 16; y++) check(got.contents().line(y) == e.getValue().contents().line(y), "unihex row");
        }

        VoxelShape s1 = Shapes.box(0, 0, 0, 1, 0.5, 1);
        VoxelShape s2 = Shapes.box(0, 0, 0, 1, 0.5, 1);
        VoxelShape s3 = Shapes.box(0, 0.5, 0, 1, 1, 1);
        check(ShapePool.intern(s1) == ShapePool.intern(s2), "shape intern");
        check(ShapePool.intern(s1) != ShapePool.intern(s3), "shape distinct");
        VoxelShape[] f1 = new VoxelShape[6], f2 = new VoxelShape[6];
        for (var d : Direction.values()) {
            f1[d.ordinal()] = s1.getFaceShape(d);
            f2[d.ordinal()] = s2.getFaceShape(d);
        }
        check(ShapePool.internFaces(f1) == ShapePool.internFaces(f2), "faces intern");
        System.out.println("ZeroDiff1201 passed: Bidi, UnihexAtlas (1000 glyphs), ShapePool, StateCachePool");
    }
}
