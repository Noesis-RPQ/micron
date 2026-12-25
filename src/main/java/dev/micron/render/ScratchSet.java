package dev.micron.render;

import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.Consumer;

public final class ScratchSet<E> extends AbstractSet<E> {
    private Object[] items;
    private int count;

    private int indexOf(Object o) {
        int n = count;
        if (n == 0) return -1;
        Object[] arr = items;
        if (o == null) {
            for (int i = 0; i < n; i++) if (arr[i] == null) return i;
            return -1;
        }
        for (int i = 0; i < n; i++) {
            Object cur = arr[i];
            if (cur == o || o.equals(cur)) return i;
        }
        return -1;
    }

    @Override public int size() { return count; }
    @Override public boolean isEmpty() { return count == 0; }
    @Override public boolean contains(Object o) { return indexOf(o) >= 0; }

    @Override public boolean add(E e) {
        if (indexOf(e) >= 0) return false;
        int n = count;
        if (items == null) items = new Object[4];
        else if (n == items.length) items = Arrays.copyOf(items, n << 1);
        items[n] = e;
        count = n + 1;
        return true;
    }

    @Override @SuppressWarnings("unchecked")
    public boolean addAll(Collection<? extends E> c) {
        if (c instanceof ScratchMap<?, ?>.KeySet view) {
            int before = count;
            ((ScratchMap<E, ?>)view.owner()).copyKeysTo(this);
            return count != before;
        }
        if (c instanceof ScratchSet<?> other) {
            int before = count;
            for (int i = 0; i < other.count; i++) add((E)other.items[i]);
            return count != before;
        }
        return super.addAll(c);
    }

    @Override public boolean remove(Object o) {
        int i = indexOf(o);
        if (i < 0) return false;
        int last = --count;
        if (i != last) items[i] = items[last];
        items[last] = null;
        return true;
    }

    @Override public void clear() {
        for (int i = 0; i < count; i++) items[i] = null;
        count = 0;
    }

    @Override @SuppressWarnings("unchecked")
    public void forEach(Consumer<? super E> action) {
        for (int i = 0; i < count; i++) action.accept((E)items[i]);
    }

    @Override public Iterator<E> iterator() {
        return new Iterator<>() {
            int i;
            boolean removable;
            @Override public boolean hasNext() { return i < count; }
            @Override @SuppressWarnings("unchecked") public E next() {
                if (i >= count) throw new NoSuchElementException();
                removable = true;
                return (E)items[i++];
            }
            @Override public void remove() {
                if (!removable) throw new IllegalStateException();
                removable = false;
                int idx = --i;
                int last = --count;
                if (idx != last) items[idx] = items[last];
                items[last] = null;
            }
        };
    }
}
