package dev.micron.geometry;

import it.unimi.dsi.fastutil.doubles.DoubleList;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.CubeVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.SliceShape;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShapePool {
    private static final int MAX_CELLS = 4096;
    private static final ConcurrentHashMap<ShapeKey, VoxelShape> SHAPES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<FacesKey, VoxelShape[]> FACES = new ConcurrentHashMap<>();

    public static VoxelShape intern(VoxelShape shape) {
        if (shape == null || shape == Shapes.empty() || shape == Shapes.block()) return shape;
        Class<?> kind = shape.getClass();
        if (kind != ArrayVoxelShape.class && kind != CubeVoxelShape.class && kind != SliceShape.class) {
            return shape;
        }
        if (shape.isEmpty()) return Shapes.empty();
        ShapeKey key = buildKey(kind, shape);
        if (key == null) return shape;
        VoxelShape existing = SHAPES.putIfAbsent(key, shape);
        return existing != null ? existing : shape;
    }

    public static VoxelShape[] internFaces(VoxelShape[] faces) {
        if (faces == null || faces.length != 6) return faces;
        for (int i = 0; i < 6; i++) faces[i] = intern(faces[i]);
        var key = new FacesKey(faces[0], faces[1], faces[2], faces[3], faces[4], faces[5]);
        VoxelShape[] existing = FACES.putIfAbsent(key, faces);
        return existing != null ? existing : faces;
    }

    private static ShapeKey buildKey(Class<?> kind, VoxelShape shape) {
        DoubleList xl = shape.getCoords(Direction.Axis.X);
        DoubleList yl = shape.getCoords(Direction.Axis.Y);
        DoubleList zl = shape.getCoords(Direction.Axis.Z);
        int nx = xl.size() - 1, ny = yl.size() - 1, nz = zl.size() - 1;
        if (nx <= 0 || ny <= 0 || nz <= 0) return null;
        long total = (long)nx * ny * nz;
        if (total > MAX_CELLS) return null;

        long[] xs = rawBits(xl);
        long[] ys = rawBits(yl);
        long[] zs = rawBits(zl);
        long[] voxels = new long[(int)((total + 63) >>> 6)];
        boolean[] ok = {true};
        try {
            shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
                if (!ok[0]) return;
                int ix0 = findRaw(xs, Double.doubleToRawLongBits(x0));
                int ix1 = findRaw(xs, Double.doubleToRawLongBits(x1));
                int iy0 = findRaw(ys, Double.doubleToRawLongBits(y0));
                int iy1 = findRaw(ys, Double.doubleToRawLongBits(y1));
                int iz0 = findRaw(zs, Double.doubleToRawLongBits(z0));
                int iz1 = findRaw(zs, Double.doubleToRawLongBits(z1));
                if (ix0 < 0 || ix1 < 0 || iy0 < 0 || iy1 < 0 || iz0 < 0 || iz1 < 0) {
                    ok[0] = false;
                    return;
                }
                for (int x = ix0; x < ix1; x++) {
                    int bx = x * ny;
                    for (int y = iy0; y < iy1; y++) {
                        int bxy = (bx + y) * nz;
                        for (int z = iz0; z < iz1; z++) {
                            int idx = bxy + z;
                            voxels[idx >>> 6] |= 1L << idx;
                        }
                    }
                }
            });
        } catch (RuntimeException ignored) {
            return null;
        }
        return ok[0] ? new ShapeKey(kind, xs, ys, zs, voxels) : null;
    }

    private static long[] rawBits(DoubleList list) {
        int n = list.size();
        long[] out = new long[n];
        for (int i = 0; i < n; i++) out[i] = Double.doubleToRawLongBits(list.getDouble(i));
        return out;
    }

    private static int findRaw(long[] arr, long raw) {
        for (int i = 0; i < arr.length; i++) if (arr[i] == raw) return i;
        return -1;
    }

    private static final class ShapeKey {
        private final Class<?> kind;
        private final long[] xs, ys, zs, voxels;
        private final int hash;

        ShapeKey(Class<?> kind, long[] xs, long[] ys, long[] zs, long[] voxels) {
            this.kind = kind;
            this.xs = xs;
            this.ys = ys;
            this.zs = zs;
            this.voxels = voxels;
            int h = System.identityHashCode(kind);
            h = 31 * h + Arrays.hashCode(xs);
            h = 31 * h + Arrays.hashCode(ys);
            h = 31 * h + Arrays.hashCode(zs);
            h = 31 * h + Arrays.hashCode(voxels);
            this.hash = h;
        }

        @Override public int hashCode() { return hash; }

        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(otherMatch(o))) return false;
            ShapeKey k = (ShapeKey)o;
            return Arrays.equals(xs, k.xs) && Arrays.equals(ys, k.ys)
                && Arrays.equals(zs, k.zs) && Arrays.equals(voxels, k.voxels);
        }

        private boolean otherMatch(Object o) {
            return o instanceof ShapeKey k && hash == k.hash && kind == k.kind;
        }
    }

    private static final class FacesKey {
        private final VoxelShape a, b, c, d, e, f;
        private final int hash;

        FacesKey(VoxelShape a, VoxelShape b, VoxelShape c, VoxelShape d, VoxelShape e, VoxelShape f) {
            this.a = a; this.b = b; this.c = c; this.d = d; this.e = e; this.f = f;
            int h = System.identityHashCode(a);
            h = 31 * h + System.identityHashCode(b);
            h = 31 * h + System.identityHashCode(c);
            h = 31 * h + System.identityHashCode(d);
            h = 31 * h + System.identityHashCode(e);
            h = 31 * h + System.identityHashCode(f);
            this.hash = h;
        }

        @Override public int hashCode() { return hash; }

        @Override public boolean equals(Object o) {
            return o instanceof FacesKey k && hash == k.hash
                && a == k.a && b == k.b && c == k.c && d == k.d && e == k.e && f == k.f;
        }
    }

    private ShapePool() {}
}
