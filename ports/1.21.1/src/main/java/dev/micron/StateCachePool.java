package dev.micron;

import java.lang.ref.WeakReference;
import java.lang.reflect.Modifier;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.Cache;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Immutable 1.21.1 state caches. The table holds no strong path to a block or its world. */
public final class StateCachePool {
    public interface Entry {
        int micron$cacheHash();
        boolean micron$sameCache(Entry other);
    }

    private static final int SIZE = 1 << 16;
    private static final int PROBES = 8;
    private static final StateCachePool POOL = !Compatibility.disabled("StateCache")
        && compatible(Cache.class) ? new StateCachePool() : null;

    @SuppressWarnings("unchecked")
    private final WeakReference<Entry>[] slots = (WeakReference<Entry>[])new WeakReference<?>[SIZE];

    StateCachePool() {}

    // Unknown per-state fields or writable scalars would invalidate the equivalence relation.
    // The two arrays have already been canonicalized in the Cache constructor.
    static boolean compatible(Class<?> type) {
        if (!Entry.class.isAssignableFrom(type) || type.getSuperclass() != Object.class) return false;
        int flags = 0, light = 0, codes = 0, shapes = 0, faces = 0, sturdy = 0;
        for (var field : type.getDeclaredFields()) {
            int modifiers = field.getModifiers();
            if (Modifier.isStatic(modifiers)) continue;
            Class<?> kind = field.getType();
            if (kind == VoxelShape[].class) faces++;
            else if (kind == boolean[].class) sturdy++;
            else if (kind == long.class && field.getName().equals("micron$codes")) codes++;
            else if (!Modifier.isFinal(modifiers)) return false;
            else if (kind == boolean.class) flags++;
            else if (kind == int.class) light++;
            else if (kind == VoxelShape.class) shapes++;
            else return false;
        }
        return flags == 4 && light == 1 && codes == 1 && shapes == 1 && faces == 1 && sturdy == 1;
    }

    public static Cache intern(Cache cache) {
        if (POOL == null || cache == null || cache.getClass() != Cache.class) return cache;
        return (Cache)(Object)POOL.share((Entry)(Object)cache);
    }

    synchronized Entry share(Entry value) {
        int h = value.micron$cacheHash() * 0x9e3779b9;
        int home = h ^ (h >>> 16);
        int free = -1;
        for (int k = 0; k < PROBES; k++) {
            int i = (home + k) & (SIZE - 1);
            WeakReference<Entry> ref = slots[i];
            Entry old = ref == null ? null : ref.get();
            if (old != null && value.micron$sameCache(old)) return old;
            if (old == null && free < 0) free = i;
            if (ref == null) break;
        }
        // A full probe range costs a sharing opportunity, never a false match.
        if (free >= 0) slots[free] = new WeakReference<>(value);
        return value;
    }
}
