package dev.micron.geometry;

import it.unimi.dsi.fastutil.doubles.DoubleList;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class FaceIndex {
    private static final Direction[] SIDES = Direction.values();
    private static final int LIMIT = 1024;
    private static final VarHandle ROWS = MethodHandles.arrayElementVarHandle(long[][].class);
    private static final VarHandle WORDS = MethodHandles.arrayElementVarHandle(long[].class);
    private static final Map<Mask, Integer> CODES = new HashMap<>();
    private static final Mask[] MASKS = new Mask[LIMIT];
    private static final long[][] VISIBLE = new long[LIMIT][];
    private static final int FULL = register(new Mask(-1, -1, -1, -1));

    private record Mask(long a, long b, long c, long d) {
        boolean exposes(Mask other) {
            return ((a & ~other.a) | (b & ~other.b) | (c & ~other.c) | (d & ~other.d)) != 0L;
        }
    }

    private static int register(Mask m) {
        Integer old = CODES.get(m);
        if (old != null) return old;
        int id = CODES.size() + 1;
        if (id >= LIMIT) return 0;
        long[] row = new long[LIMIT / 64];
        for (int i = 1; i < id; i++) {
            if (m.exposes(MASKS[i])) row[i >>> 6] |= 1L << i;
            if (MASKS[i].exposes(m)) {
                long[] existing = VISIBLE[i];
                WORDS.setRelease(existing, id >>> 6, existing[id >>> 6] | (1L << id));
            }
        }
        MASKS[id] = m;
        ROWS.setRelease(VISIBLE, id, row);
        CODES.put(m, id);
        return id;
    }

    // Six 10-bit codes in direction order. Zero keeps the vanilla path.
    public static synchronized long pack(VoxelShape[] faces) {
        if (faces == null || faces.length != SIDES.length) return 0;
        long codes = 0;
        for (Direction side : SIDES) {
            VoxelShape face = faces[side.ordinal()];
            if (face == null || face == Shapes.empty()) continue;
            int id = face == Shapes.block() ? FULL : project(face, side.getAxis());
            codes |= (long)id << (side.ordinal() * 10);
        }
        return codes;
    }

    private static boolean exact(DoubleList coords) {
        int n = coords.size();
        if (n < 2 || n > 17) return false;
        double last = -1;
        for (int i = 0; i < n; i++) {
            double x = coords.getDouble(i) * 16.0;
            if (x < 0 || x > 16 || x <= last || x != (int)x) return false;
            last = x;
        }
        return true;
    }

    private static int project(VoxelShape face, Direction.Axis normal) {
        // An exact extrusion over one full cell, with no rounding of coordinates.
        DoubleList depth = face.getCoords(normal);
        if (depth.size() != 2 || depth.getDouble(0) != 0.0 || depth.getDouble(1) != 1.0) return 0;
        Direction.Axis u = normal == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        Direction.Axis v = normal == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
        if (!exact(face.getCoords(u)) || !exact(face.getCoords(v))) return 0;
        long[] bits = new long[4];
        face.forAllBoxes((x0,y0,z0,x1,y1,z1) -> {
            int left = (int)(16 * u.choose(x0,y0,z0));
            int right = (int)(16 * u.choose(x1,y1,z1));
            int top = (int)(16 * v.choose(x0,y0,z0));
            int bottom = (int)(16 * v.choose(x1,y1,z1));
            long line = (1L << right) - (1L << left);
            for (int y = top; y < bottom; y++) bits[y >>> 2] |= line << (16 * (y & 3));
        });
        if ((bits[0] | bits[1] | bits[2] | bits[3]) == 0) return 0;
        return register(new Mask(bits[0], bits[1], bits[2], bits[3]));
    }

    public static boolean visible(int first, int second) {
        long[] row = (long[])ROWS.getAcquire(VISIBLE, first);
        return row == null || (((long)WORDS.getAcquire(row, second >>> 6)) & (1L << second)) != 0;
    }

    private FaceIndex() {}
}
