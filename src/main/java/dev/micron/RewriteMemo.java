package dev.micron;

import com.mojang.datafixers.RewriteResult;
import com.mojang.datafixers.TypeRewriteRule;
import com.mojang.datafixers.functions.PointFreeRule;
import com.mojang.datafixers.types.Type;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

public final class RewriteMemo {
    private static final int TOP_LIMIT = 256;
    private static final Map<Key, Optional<? extends RewriteResult<?, ?>>> TOP = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, Optional<? extends RewriteResult<?, ?>>> eldest) {
            return size() > TOP_LIMIT;
        }
    };
    private static final ThreadLocal<Scope> SCOPE = ThreadLocal.withInitial(Scope::new);
    private static final Object LAZY_LOCK = new Object();
    private static int lazyDepth;
    private static ConcurrentHashMap<Key, Optional<? extends RewriteResult<?, ?>>> lazyMemo;

    private record Key(Type<?> type, TypeRewriteRule rule, PointFreeRule optimizationRule) {}

    private static final class Scope {
        int depth;
        Map<Key, Optional<? extends RewriteResult<?, ?>>> active;
        Batch batch;
    }

    public static final class Batch {
        private volatile ConcurrentHashMap<Key, Optional<? extends RewriteResult<?, ?>>> memo = new ConcurrentHashMap<>();
        private final TypeGraph graph = new TypeGraph();

        public Executor wrap(Executor delegate) {
            return task -> delegate.execute(() -> {
                Scope scope = SCOPE.get();
                Batch prior = scope.batch;
                scope.batch = this;
                try {
                    graph.run(() -> {
                        task.run();
                        return null;
                    });
                } finally {
                    scope.batch = prior;
                    if (prior == null && scope.depth == 0) SCOPE.remove();
                }
            });
        }

        public void release() {
            ConcurrentHashMap<Key, Optional<? extends RewriteResult<?, ?>>> map = memo;
            memo = null;
            if (map != null) map.clear();
        }
    }

    public static Batch beginBatch() {
        return new Batch();
    }

    public static CompletableFuture<?> attach(CompletableFuture<?> future, Batch batch) {
        if (future != null && batch != null) future.whenComplete((v, err) -> batch.release());
        return future;
    }

    @SuppressWarnings("unchecked")
    public static <A> Optional<RewriteResult<A, ?>> rewrite(Type<A> type, TypeRewriteRule rule, PointFreeRule fRule) {
        Key key = new Key(type, rule, fRule);
        Scope scope = SCOPE.get();

        if (scope.depth > 0) {
            Map<Key, Optional<? extends RewriteResult<?, ?>>> active = scope.active;
            Optional<? extends RewriteResult<?, ?>> hit = active.get(key);
            if (hit != null) return (Optional<RewriteResult<A, ?>>)hit;
            Optional<RewriteResult<A, ?>> computed = compute(type, rule, fRule);
            if (computed != null) active.put(key, computed);
            return computed;
        }

        Optional<? extends RewriteResult<?, ?>> top;
        synchronized (TOP) {
            top = TOP.get(key);
        }
        if (top != null) return (Optional<RewriteResult<A, ?>>)top;

        Batch batch = scope.batch;
        ConcurrentHashMap<Key, Optional<? extends RewriteResult<?, ?>>> shared = batch != null ? batch.memo : null;
        boolean lazy = shared == null;
        if (lazy) shared = enterLazy();
        Optional<RewriteResult<A, ?>> computed;
        try {
            Optional<? extends RewriteResult<?, ?>> hit = shared.get(key);
            if (hit != null) return (Optional<RewriteResult<A, ?>>)hit;
            scope.active = shared;
            scope.depth = 1;
            computed = compute(type, rule, fRule);
            if (computed != null) shared.put(key, computed);
        } finally {
            scope.depth = 0;
            scope.active = null;
            if (lazy) exitLazy();
        }

        if (lazy && computed != null) {
            synchronized (TOP) {
                TOP.put(key, computed);
            }
        }
        return computed;
    }

    private static ConcurrentHashMap<Key, Optional<? extends RewriteResult<?, ?>>> enterLazy() {
        synchronized (LAZY_LOCK) {
            if (lazyDepth++ == 0) lazyMemo = new ConcurrentHashMap<>(256);
            return lazyMemo;
        }
    }

    private static void exitLazy() {
        synchronized (LAZY_LOCK) {
            if (--lazyDepth == 0) lazyMemo = null;
        }
    }

    private static <A> Optional<RewriteResult<A, ?>> compute(Type<A> type, TypeRewriteRule rule, PointFreeRule fRule) {
        return rule.rewrite(type).flatMap(r -> r.view().rewrite(fRule).map(v -> RewriteResult.create(v, r.recData())));
    }

    private RewriteMemo() {}
}

