package dev.micron;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Exercises lifetime and concurrency independently of the end-to-end upgrade sweep. */
public final class FoldCacheOracle {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static Object field(String name) throws ReflectiveOperationException {
        var field = FoldCache.class.getDeclaredField(name);
        field.setAccessible(true);
        synchronized (FoldCache.class) {
            return field.get(null);
        }
    }

    public static void main(String[] args) throws Exception {
        var original = new ConcurrentHashMap<>();
        var foreign = new HashMap<>();
        check(FoldCache.applied(original) == original, "standalone use");
        check(FoldCache.enter(), "outer update");
        check(FoldCache.applied(foreign) == foreign, "foreign map");
        check(field("shared") == null, "no eager cache");
        Map<?, ?> table = FoldCache.applied(original);
        check(table != original && !FoldCache.enter(), "recursive update");
        int threads = 8;
        var start = new CountDownLatch(1);
        var jobs = new ArrayList<Future<?>>();
        try (var executor = Executors.newFixedThreadPool(threads)) {
            for (int t = 0; t < threads; t++) {
                jobs.add(executor.submit(() -> {
                    start.await();
                    for (int i = 0; i < 1000; i++) {
                        check(FoldCache.enter(), "outer worker");
                        try {
                            check(FoldCache.applied(original) == table, "concurrent update");
                        } finally {
                            FoldCache.leave();
                        }
                        check(FoldCache.applied(original) == original, "worker scope leak");
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var job : jobs) job.get();
            check(field("users").equals(1), "nested lease count");
            check(FoldCache.applied(original) == table, "lost active table");
        } finally {
            FoldCache.leave();
        }
        check(FoldCache.enter(), "next update");
        try {
            check(FoldCache.applied(original) == table, "burst reuse");
        } finally {
            FoldCache.leave();
        }
        check(field("users").equals(0), "last release");
        if (args.length != 0 && args[0].equals("--expiry")) {
            long deadline = System.nanoTime() + 10_000_000_000L;
            while (field("shared") != null && System.nanoTime() < deadline) Thread.sleep(50);
            check(field("shared") == null, "strong reference retained after idle period");
            // Simulate losing the weak reference without forcing a VM-wide collection.
            ((WeakReference<?>)field("recent")).clear();
            check(FoldCache.enter(), "fresh update");
            try {
                check(FoldCache.applied(original) != table, "did not start a fresh generation");
            } finally {
                FoldCache.leave();
            }
        }
        System.out.println("FoldCacheOracle passed");
    }
}
