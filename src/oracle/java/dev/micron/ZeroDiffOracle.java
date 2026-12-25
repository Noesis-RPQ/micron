package dev.micron;

import dev.micron.font.UnihexAtlas;
import dev.micron.geometry.ShapePool;
import dev.micron.render.BidiFast;
import dev.micron.render.ScratchMap;
import dev.micron.render.ScratchSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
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

public final class ZeroDiffOracle {
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    private static List<String> collect(FormattedCharSequence seq) {
        var out = new ArrayList<String>();
        seq.accept((idx, style, cp) -> {
            out.add(cp + "@" + style);
            return true;
        });
        return out;
    }

    private static void verifyBidi() {
        FormattedText[] ltrCases = {
            FormattedText.EMPTY,
            FormattedText.of(""),
            FormattedText.of("FPS: 746 (p99 3.32ms)"),
            FormattedText.of("Привет мир! 12345 [X: -42, Y: 64, Z: 108]"),
            FormattedText.of("\u00a7aGreen\u00a7r \u00a7lBold\u00a7oItalic\u00a7r normal\tTabbed"),
            Component.literal("Hello ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("Мир").withStyle(ChatFormatting.AQUA)),
            Component.literal("A").withStyle(ChatFormatting.RED)
                .append(Component.literal("B").withStyle(ChatFormatting.GREEN))
                .append(Component.literal("C").withStyle(ChatFormatting.BLUE))
                .append(Component.literal("\u00a7eD\u00a7fE"))
        };
        for (FormattedText text : ltrCases) {
            FormattedCharSequence fast = BidiFast.tryLtr(text);
            check(fast != null, "Expected LTR fast-path for: " + text);
            FormattedCharSequence ref = FormattedBidiReorder.reorder(text, false);
            check(collect(fast).equals(collect(ref)), "Bidi mismatch for: " + text);
        }

        FormattedText[] fallbackCases = {
            FormattedText.of("\u0645\u0631\u062d\u0628\u0627"),
            FormattedText.of("\u05e9\u05dc\u05d5\u05dd"),
            FormattedText.of("FPS: 100 \u0645\u0631\u062d\u0628\u0627"),
            FormattedText.of("line1\nline2"),
            FormattedText.of("a\rb"),
            FormattedText.of("a\u200Fb"),
            FormattedText.of("hi \uD83D\uDE00"),
            FormattedText.of("\u4e2d\u6587")
        };
        for (FormattedText text : fallbackCases) {
            check(BidiFast.tryLtr(text) == null, "Expected fallback for: " + text);
        }
    }

    private static void verifyScratchCollections() {
        var rng = new Random(42);
        var map = new ScratchMap<String, Integer>();
        var ref = new HashMap<String, Integer>();
        var set = new ScratchSet<String>();
        var refSet = new HashSet<String>();
        String[] keys = new String[24];
        for (int i = 0; i < keys.length; i++) keys[i] = i == 0 ? null : "Uniform" + i;

        for (int step = 0; step < 5000; step++) {
            int op = rng.nextInt(10);
            String k = keys[rng.nextInt(keys.length)];
            if (op <= 2) {
                int v = rng.nextInt(1000);
                check(Objects.equals(map.put(k, v), ref.put(k, v)), "put");
                check(set.add(k) == refSet.add(k), "set.add");
            } else if (op == 3) {
                check(Objects.equals(map.remove(k), ref.remove(k)), "remove");
                check(set.remove(k) == refSet.remove(k), "set.remove");
            } else if (op == 4) {
                check(set.addAll(map.keySet()) == refSet.addAll(ref.keySet()), "addAll(keySet)");
            } else if (op == 5 && rng.nextInt(20) == 0) {
                map.clear(); ref.clear();
                set.clear(); refSet.clear();
            } else if (op == 6) {
                int v = rng.nextInt(1000);
                check(Objects.equals(map.putIfAbsent(k, v), ref.putIfAbsent(k, v)), "putIfAbsent");
            } else if (op == 7) {
                int v = rng.nextInt(1000);
                check(Objects.equals(map.computeIfAbsent(k, s -> v), ref.computeIfAbsent(k, s -> v)), "computeIfAbsent");
            } else if (op == 8) {
                int v = rng.nextInt(1000);
                check(Objects.equals(map.merge(k, v, Integer::sum), ref.merge(k, v, Integer::sum)), "merge");
                check(Objects.equals(map.replace(k, v), ref.replace(k, v)), "replace");
            } else {
                check(Objects.equals(map.get(k), ref.get(k)), "get");
                check(map.containsKey(k) == ref.containsKey(k), "containsKey");
                check(set.contains(k) == refSet.contains(k), "set.contains");
            }
            check(map.size() == ref.size() && map.isEmpty() == ref.isEmpty(), "map size");
            check(map.equals(ref) && ref.equals(map) && map.hashCode() == ref.hashCode(), "map equals/hash");
            check(set.size() == refSet.size() && set.equals(refSet), "set equals");
            check(map.keySet().equals(ref.keySet()), "keySet equals");
            check(map.entrySet().equals(ref.entrySet()), "entrySet equals");
        }
        var it = set.iterator();
        if (it.hasNext()) {
            it.next();
            it.remove();
            boolean threw = false;
            try { it.remove(); } catch (IllegalStateException expected) { threw = true; }
            check(threw, "double iterator.remove must throw");
        }
    }

    private static void verifyUnihex() {
        var rng = new Random(999);
        var map = new CodepointMap<UnihexProvider.Glyph>(UnihexProvider.Glyph[]::new, UnihexProvider.Glyph[][]::new);
        var empty = UnihexAtlas.compact(map);
        check(empty != null && empty.supportedGlyphs().isEmpty() && empty.get(0) == null, "empty atlas");
        int[] widths = {8, 16, 24, 32};
        var expected = new HashMap<Integer, UnihexProvider.Glyph>();
        int[] codePoints = new int[2000];
        for (int i = 0; i < codePoints.length; i++) {
            int cp = i < 512 ? i : (i < 1500 ? 0x4E00 + i : 0x1F000 + (i - 1500) * 17);
            if (i == codePoints.length - 1) cp = Character.MAX_CODE_POINT;
            codePoints[i] = cp;
            int bw = i < 256 ? 16 : i < 512 ? 32 : widths[rng.nextInt(widths.length)];
            int[] rows = new int[16];
            for (int y = 0; y < 16; y++) {
                if (i < 256) {
                    // Force all 256 dictionary indices, raw words, and gaps within a single glyph.
                    rows[y] = (y == 3 ? 0 : y == 5 ? 0x8000 + i : i + 1) << 16;
                    continue;
                }
                if (i < 512) {
                    rows[y] = -1; // Every record in this page has the maximum length.
                    continue;
                }
                if (cp == Character.MAX_CODE_POINT) continue;
                if (rng.nextInt(4) == 0) continue;
                int raw = rng.nextInt();
                rows[y] = switch (bw) {
                    case 8 -> raw & 0xFF000000;
                    case 16 -> raw & 0xFFFF0000;
                    default -> raw;
                };
            }
            UnihexProvider.LineData ld = new UnihexProvider.LineData() {
                @Override public int line(int y) { return rows[y]; }
                @Override public int bitWidth() { return bw; }
            };
            int dims = ld.calculateWidth();
            int left = UnihexProvider.Dimensions.left(dims);
            int right = UnihexProvider.Dimensions.right(dims);
            if (i == 0) {
                left = 3; right = 8; // The packed form would collide with the escape code.
            } else if (i >= 256 && i < 512) {
                left = Byte.MIN_VALUE; right = Byte.MAX_VALUE;
            } else if (rng.nextInt(5) == 0) {
                left = rng.nextInt(16) - 2;
                right = left + rng.nextInt(16);
            }
            var glyph = new UnihexProvider.Glyph(ld, left, right);
            map.put(cp, glyph);
            expected.put(cp, glyph);
        }

        UnihexAtlas atlas = UnihexAtlas.compact(map);
        check(atlas != null, "UnihexAtlas.compact returned null");
        check(atlas.supportedGlyphs().equals(map.keySet()), "supportedGlyphs mismatch");
        for (int cp : codePoints) {
            UnihexProvider.Glyph ref = expected.get(cp);
            UnihexProvider.Glyph got = atlas.get(cp);
            check(got != null, "missing glyph " + cp);
            check(got.left() == ref.left() && got.right() == ref.right() && got.width() == ref.width(), "dims mismatch");
            check(got.contents().bitWidth() == ref.contents().bitWidth(), "bitWidth mismatch");
            for (int y = 0; y < 16; y++) {
                check(got.contents().line(y) == ref.contents().line(y), "row mismatch at y=" + y);
            }
        }
        check(atlas.get(0x10FFFE) == null && atlas.get(-1) == null && atlas.get(0x110000) == null,
            "absent glyph check");
        UnihexProvider.Glyph sample = atlas.get(codePoints[0]);
        check(sample.contents().line(-1) == 0 && sample.contents().line(16) == 0, "line bounds");
        map.put(0, new UnihexProvider.Glyph(sample.contents(), -129, 8));
        check(UnihexAtlas.compact(map) == null, "unrepresentable glyph bounds");
        map.put(0, new UnihexProvider.Glyph(new UnihexProvider.LineData() {
            @Override public int line(int y) { return 1; }
            @Override public int bitWidth() { return 16; }
        }, 0, 15));
        check(UnihexAtlas.compact(map) == null, "nonzero glyph padding");
    }

    private static void verifyShapes() {
        VoxelShape slabA = Shapes.box(0.0, 0.0, 0.0, 1.0, 0.5, 1.0);
        VoxelShape slabB = Shapes.box(0.0, 0.0, 0.0, 1.0, 0.5, 1.0);
        VoxelShape slabTop = Shapes.box(0.0, 0.5, 0.0, 1.0, 1.0, 1.0);
        check(ShapePool.intern(slabA) == ShapePool.intern(slabB), "identical slabs must deduplicate");
        check(ShapePool.intern(slabA) != ShapePool.intern(slabTop), "distinct slabs must not merge");

        VoxelShape stairsA = Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0, 0.5, 0, 0.5, 1, 1));
        VoxelShape stairsB = Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0, 0.5, 0, 0.5, 1, 1));
        VoxelShape stairsC = Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0.5, 0.5, 0, 1, 1, 1));
        check(ShapePool.intern(stairsA) == ShapePool.intern(stairsB), "identical stairs must deduplicate");
        check(ShapePool.intern(stairsA) != ShapePool.intern(stairsC), "distinct stairs must not merge");

        VoxelShape[] facesA = new VoxelShape[6];
        VoxelShape[] facesB = new VoxelShape[6];
        for (Direction d : Direction.values()) {
            facesA[d.ordinal()] = stairsA.getFaceShape(d);
            facesB[d.ordinal()] = stairsB.getFaceShape(d);
        }
        VoxelShape[] internedA = ShapePool.internFaces(facesA);
        VoxelShape[] internedB = ShapePool.internFaces(facesB);
        check(internedA == internedB, "identical face arrays must deduplicate");
        for (int i = 0; i < 6; i++) {
            check(internedA[i].toAabbs().equals(stairsA.getFaceShape(Direction.values()[i]).toAabbs()), "face AABBs");
        }
    }

    public static void main(String[] args) {
        verifyBidi();
        verifyScratchCollections();
        verifyUnihex();
        verifyShapes();
        System.out.println("ZeroDiffOracle passed: Bidi, ScratchMap/Set, UnihexAtlas (2000 glyphs), ShapePool");
    }
}
