package dev.micron.geometry;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.model.BakedQuad;

public final class QuadPool {
    private static final ConcurrentHashMap<Key, BakedQuad> QUADS = new ConcurrentHashMap<>(4096);

    private record Key(int[] vertices, int tintIndex, Object direction, Object sprite, boolean shade, int hash) {
        static Key of(BakedQuad q) {
            int[] v = q.getVertices();
            int h = Arrays.hashCode(v);
            h = 31 * h + q.getTintIndex();
            h = 31 * h + System.identityHashCode(q.getDirection());
            h = 31 * h + System.identityHashCode(q.getSprite());
            h = 31 * h + (q.isShade() ? 1 : 0);
            return new Key(v, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), h);
        }

        @Override public int hashCode() { return hash; }

        @Override public boolean equals(Object o) {
            return o instanceof Key k && hash == k.hash && tintIndex == k.tintIndex
                && direction == k.direction && sprite == k.sprite && shade == k.shade
                && Arrays.equals(vertices, k.vertices);
        }
    }

    public static BakedQuad share(BakedQuad quad) {
        if (quad == null || quad.getClass() != BakedQuad.class) return quad;
        BakedQuad existing = QUADS.putIfAbsent(Key.of(quad), quad);
        return existing != null ? existing : quad;
    }

    public static void clear() {
        QUADS.clear();
    }

    private QuadPool() {}
}
