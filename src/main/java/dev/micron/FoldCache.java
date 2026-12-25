package dev.micron;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * DFU's applied fold results are large. Keep them through a burst of upgrades, then
 * let GC reclaim them. The much smaller family-to-function cache stays in DFU.
 */
public final class FoldCache {
    private static final boolean ENABLED = !Compatibility.disabled("FoldCache");
    private static final long IDLE_NANOS = TimeUnit.SECONDS.toNanos(4);
    private static final Map<?, ?> UNUSED = Map.of();
    private static final ThreadLocal<Map<?, ?>> ACTIVE = new ThreadLocal<>();

    // Guarded by FoldCache.class. No lock is held across a user rule, fold or map lookup.
    private static ConcurrentHashMap<?, ?> shared;
    private static WeakReference<ConcurrentHashMap<?, ?>> recent = new WeakReference<>(null);
    private static int users;
    private static long idleSince;

    /** Only the outermost update owns a lease. Updates that never fold need no map. */
    public static boolean enter() {
        if (!ENABLED || ACTIVE.get() != null) return false;
        ACTIVE.set(UNUSED);
        return true;
    }

    public static void leave() {
        Map<?, ?> table = ACTIVE.get();
        ACTIVE.remove();
        if (table != UNUSED && table != null) release();
    }

    public static Map<?, ?> applied(Map<?, ?> original) {
        Map<?, ?> table = ACTIVE.get();
        if (table == null || original.getClass() != ConcurrentHashMap.class) return original;
        if (table == UNUSED) {
            table = acquire();
            ACTIVE.set(table);
        }
        return table;
    }

    private static synchronized ConcurrentHashMap<?, ?> acquire() {
        if (shared == null) {
            shared = recent.get();
            if (shared == null) {
                shared = new ConcurrentHashMap<>();
                recent = new WeakReference<>(shared);
            }
            schedule(IDLE_NANOS);
        }
        users++;
        return shared;
    }

    private static synchronized void release() {
        if (--users == 0) idleSince = System.nanoTime();
    }

    private static void schedule(long delay) {
        // A single pending check per burst, with no dedicated thread or task per item.
        CompletableFuture.delayedExecutor(delay, TimeUnit.NANOSECONDS).execute(FoldCache::expire);
    }

    private static synchronized void expire() {
        long remaining = users == 0 ? IDLE_NANOS - (System.nanoTime() - idleSince) : IDLE_NANOS;
        if (remaining > 0) {
            schedule(remaining);
        } else {
            // Never clear an existing map or request a collection. A later update may
            // still reuse this generation until the collector clears its weak reference.
            shared = null;
        }
    }

    private FoldCache() {}
}
