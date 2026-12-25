package dev.micron;

import com.mojang.datafixers.types.Func;
import com.mojang.datafixers.types.Type;
import com.mojang.datafixers.types.templates.CompoundList.CompoundListType;
import com.mojang.datafixers.types.templates.List.ListType;
import com.mojang.datafixers.types.templates.Named.NamedType;
import com.mojang.datafixers.types.templates.Product.ProductType;
import com.mojang.datafixers.types.templates.Sum.SumType;
import com.mojang.datafixers.types.templates.Tag.TagType;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

public final class TypeGraph {
    private static final int SIZE = 1 << 18;
    private static final int MASK = SIZE - 1;
    private static final int PROBES = 4;
    private static final ThreadLocal<TypeGraph> ACTIVE = new ThreadLocal<>();
    // Split the former 1 MiB + header reference array below G1's large-object threshold.
    // The logical probe sequence and volatile slot access are unchanged across segments.
    private static final int SHIFT = 16, SEGMENT = 1 << SHIFT;
    private static final VarHandle SLOT = MethodHandles.arrayElementVarHandle(Type[].class);
    private final Type<?>[][] nodes = new Type<?>[SIZE / SEGMENT][SEGMENT];

    private Type<?> read(int i) {
        return (Type<?>)SLOT.getVolatile(nodes[i >>> SHIFT], i & (SEGMENT - 1));
    }

    private void write(int i, Type<?> value) {
        SLOT.setVolatile(nodes[i >>> SHIFT], i & (SEGMENT - 1), value);
    }

    public static <T> T build(Supplier<T> action) {
        return new TypeGraph().run(action);
    }

    private static volatile WeakReference<TypeGraph> recent = new WeakReference<>(null);

    public static <T> T convert(Supplier<T> action) {
        if (ACTIVE.get() != null) return action.get();
        TypeGraph graph = recent.get();
        if (graph == null) graph = acquire();
        return graph.run(action);
    }

    private static synchronized TypeGraph acquire() {
        TypeGraph graph = recent.get();
        if (graph == null) recent = new WeakReference<>(graph = new TypeGraph());
        return graph;
    }

    public static Executor scoped(Executor delegate) {
        var graph = new TypeGraph();
        return task -> delegate.execute(() -> graph.run(() -> {
            task.run();
            return null;
        }));
    }

    <T> T run(Supplier<T> action) {
        TypeGraph outer = ACTIVE.get();
        ACTIVE.set(this);
        try {
            return action.get();
        } finally {
            if (outer == null) ACTIVE.remove();
            else ACTIVE.set(outer);
        }
    }

    public static Type<?> share(Type<?> node) {
        TypeGraph graph = ACTIVE.get();
        if (graph == null || node == null) return node;
        Class<?> kind = node.getClass();
        if (kind == SumType.class) {
            var x = (SumType<?, ?>)node;
            return graph.find(node, x.first(), x.second());
        }
        if (kind == ProductType.class) {
            var x = (ProductType<?, ?>)node;
            return graph.find(node, x.first(), x.second());
        }
        if (kind == TagType.class) {
            var x = (TagType<?>)node;
            return graph.findNamed(node, x.name(), x.element());
        }
        if (kind == Func.class) {
            var x = (Func<?, ?>)node;
            return graph.find(node, x.first(), x.second());
        }
        if (kind == ListType.class) {
            var x = (ListType<?>)node;
            return graph.find(node, x.getElement(), null);
        }
        if (kind == NamedType.class) {
            var x = (NamedType<?>)node;
            return graph.findNamed(node, x.name(), x.element());
        }
        if (kind == CompoundListType.class) {
            var x = (CompoundListType<?, ?>)node;
            return graph.find(node, x.getKey(), x.getElement());
        }
        return node;
    }

    private Type<?> find(Type<?> node, Object a, Object b) {
        int hash = System.identityHashCode(a) * 31 + System.identityHashCode(b);
        hash = hash * 31 + System.identityHashCode(node.getClass());
        int base = (hash ^ (hash >>> 16)) & MASK;
        int empty = -1;
        // The hash selects slots only. Never merge distinct recursive families via Type.equals.
        for (int p = 0; p < PROBES; p++) {
            int index = (base + p) & MASK;
            Type<?> old = read(index);
            if (old == null) {
                empty = index;
                break; // Slots are never deleted.
            }
            if (old.getClass() != node.getClass()) continue;
            if (old instanceof SumType<?, ?> x && x.first() == a && x.second() == b) return old;
            if (old instanceof ProductType<?, ?> x && x.first() == a && x.second() == b) return old;
            if (old instanceof Func<?, ?> x && x.first() == a && x.second() == b) return old;
            if (old instanceof ListType<?> x && x.getElement() == a) return old;
            if (old instanceof CompoundListType<?, ?> x && x.getKey() == a && x.getElement() == b) return old;
        }
        write(empty >= 0 ? empty : ((base + (hash & (PROBES - 1))) & MASK), node);
        return node;
    }

    private Type<?> findNamed(Type<?> node, String name, Type<?> element) {
        int hash = Objects.hashCode(name) * 31 + System.identityHashCode(element);
        hash = hash * 31 + System.identityHashCode(node.getClass());
        int base = (hash ^ (hash >>> 16)) & MASK;
        int empty = -1;
        for (int p = 0; p < PROBES; p++) {
            int index = (base + p) & MASK;
            Type<?> old = read(index);
            if (old == null) {
                empty = index;
                break;
            }
            if (old.getClass() != node.getClass()) continue;
            if (old instanceof TagType<?> x && x.element() == element && Objects.equals(x.name(), name)) return old;
            if (old instanceof NamedType<?> x && x.element() == element && Objects.equals(x.name(), name)) return old;
        }
        write(empty >= 0 ? empty : ((base + (hash & (PROBES - 1))) & MASK), node);
        return node;
    }
}

