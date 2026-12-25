package dev.micron.geometry;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.renderer.block.model.BakedQuad;

public final class QuadPool {
    // A pool belongs to one ModelBakery.PartCacheImpl, never to a resource generation after it.
    // Unknown instance fields may carry additional per-quad state.
    private static final boolean STANDARD = BakedQuad.class.isRecord()
        && Arrays.stream(BakedQuad.class.getDeclaredFields()).filter(f -> !Modifier.isStatic(f.getModifiers())).count()
            == BakedQuad.class.getRecordComponents().length;
    private static final int MASK = (1 << 18) - 1;
    private final AtomicReferenceArray<BakedQuad> slots = STANDARD ? new AtomicReferenceArray<>(MASK + 1) : null;

    public BakedQuad share(BakedQuad q) {
        if (!STANDARD || q == null) return q;
        int h = System.identityHashCode(q.sprite());
        h = h * 31 + System.identityHashCode(q.position0());
        h = h * 31 + System.identityHashCode(q.position2());
        h = h * 31 + Long.hashCode(q.packedUV0());
        h = (h ^ (h >>> 16)) * 0x9e3779b9;
        int start = h ^ (h >>> 16);
        for (int i = 0; i < 24; ++i) {
            int slot = (start + i) & MASK;
            BakedQuad existing = slots.get(slot);
            if (existing == null) {
                if (slots.compareAndSet(slot, null, q)) return q;
                existing = slots.get(slot);
            }
            if (same(q,existing)) return existing;
        }
        return q;
    }

    private static boolean same(BakedQuad a, BakedQuad b) {
        return a.position0() == b.position0() && a.position1() == b.position1()
            && a.position2() == b.position2() && a.position3() == b.position3()
            && a.packedUV0() == b.packedUV0() && a.packedUV1() == b.packedUV1()
            && a.packedUV2() == b.packedUV2() && a.packedUV3() == b.packedUV3()
            && a.sprite() == b.sprite() && a.direction() == b.direction()
            && a.tintIndex() == b.tintIndex() && a.shade() == b.shade()
            && a.lightEmission() == b.lightEmission();
    }
}
