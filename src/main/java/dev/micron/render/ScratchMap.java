package dev.micron.render;

import java.util.AbstractCollection;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class ScratchMap<K, V> extends HashMap<K, V> {
    // Each entry occupies two adjacent slots: key, then value.
    private Object[] entries;
    private int count;
    private Set<K> keyView;
    private Collection<V> valueView;
    private Set<Map.Entry<K, V>> entryView;

    public ScratchMap() {
        super(0);
    }

    private int indexOf(Object key) {
        int n = count;
        if (n == 0) return -1;
        Object[] pairs = entries;
        if (key == null) {
            for (int i = 0; i < n; i++) if (pairs[2 * i] == null) return i;
            return -1;
        }
        for (int i = 0; i < n; i++) {
            Object k = pairs[2 * i];
            if (k == key || key.equals(k)) return i;
        }
        return -1;
    }

    private void append(K key, V value) {
        int n = count;
        if (entries == null) {
            entries = new Object[12];
        } else if (2 * n == entries.length) {
            // Six pairs cover the usual uniforms. Grow to ten, then sixteen, then double.
            int capacity = n == 6 ? 10 : n == 10 ? 16 : n << 1;
            entries = Arrays.copyOf(entries, 2 * capacity);
        }
        entries[2 * n] = key;
        entries[2 * n + 1] = value;
        count = n + 1;
    }

    private void removeAt(int index) {
        int last = --count;
        if (index != last) {
            entries[2 * index] = entries[2 * last];
            entries[2 * index + 1] = entries[2 * last + 1];
        }
        entries[2 * last] = null;
        entries[2 * last + 1] = null;
    }

    @Override public int size() { return count; }
    @Override public boolean isEmpty() { return count == 0; }
    @Override public boolean containsKey(Object key) { return indexOf(key) >= 0; }

    @Override public boolean containsValue(Object value) {
        for (int i = 0; i < count; i++) if (Objects.equals(entries[2 * i + 1], value)) return true;
        return false;
    }

    @Override @SuppressWarnings("unchecked")
    public V get(Object key) {
        int i = indexOf(key);
        return i >= 0 ? (V)entries[2 * i + 1] : null;
    }

    @Override @SuppressWarnings("unchecked")
    public V getOrDefault(Object key, V defaultValue) {
        int i = indexOf(key);
        return i >= 0 ? (V)entries[2 * i + 1] : defaultValue;
    }

    @Override @SuppressWarnings("unchecked")
    public V put(K key, V value) {
        int i = indexOf(key);
        if (i >= 0) {
            V old = (V)entries[2 * i + 1];
            entries[2 * i + 1] = value;
            return old;
        }
        append(key, value);
        return null;
    }

    @Override @SuppressWarnings("unchecked")
    public V putIfAbsent(K key, V value) {
        int i = indexOf(key);
        if (i >= 0) {
            V old = (V)entries[2 * i + 1];
            if (old == null) entries[2 * i + 1] = value;
            return old;
        }
        append(key, value);
        return null;
    }

    @Override @SuppressWarnings("unchecked")
    public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        Objects.requireNonNull(mappingFunction);
        int i = indexOf(key);
        if (i >= 0 && entries[2 * i + 1] != null) return (V)entries[2 * i + 1];
        V next = mappingFunction.apply(key);
        if (next != null) {
            if (i >= 0) entries[2 * i + 1] = next;
            else append(key, next);
        }
        return next;
    }

    @Override @SuppressWarnings("unchecked")
    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        int i = indexOf(key);
        if (i < 0 || entries[2 * i + 1] == null) return null;
        V next = remappingFunction.apply(key, (V)entries[2 * i + 1]);
        if (next != null) entries[2 * i + 1] = next;
        else removeAt(i);
        return next;
    }

    @Override @SuppressWarnings("unchecked")
    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        int i = indexOf(key);
        V old = i >= 0 ? (V)entries[2 * i + 1] : null;
        V next = remappingFunction.apply(key, old);
        if (next == null) {
            if (i >= 0) removeAt(i);
            return null;
        }
        if (i >= 0) entries[2 * i + 1] = next;
        else append(key, next);
        return next;
    }

    @Override @SuppressWarnings("unchecked")
    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        Objects.requireNonNull(value);
        Objects.requireNonNull(remappingFunction);
        int i = indexOf(key);
        V old = i >= 0 ? (V)entries[2 * i + 1] : null;
        V next = old == null ? value : remappingFunction.apply(old, value);
        if (next == null) {
            if (i >= 0) removeAt(i);
            return null;
        }
        if (i >= 0) entries[2 * i + 1] = next;
        else append(key, next);
        return next;
    }

    @Override @SuppressWarnings("unchecked")
    public V replace(K key, V value) {
        int i = indexOf(key);
        if (i < 0) return null;
        V old = (V)entries[2 * i + 1];
        entries[2 * i + 1] = value;
        return old;
    }

    @Override public boolean replace(K key, V oldValue, V newValue) {
        int i = indexOf(key);
        if (i < 0 || !Objects.equals(entries[2 * i + 1], oldValue)) return false;
        entries[2 * i + 1] = newValue;
        return true;
    }

    @Override @SuppressWarnings("unchecked")
    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        Objects.requireNonNull(function);
        for (int i = 0; i < count; i++) entries[2 * i + 1] = function.apply((K)entries[2 * i], (V)entries[2 * i + 1]);
    }

    @Override public void putAll(Map<? extends K, ? extends V> m) {
        if (m instanceof ScratchMap<?, ?> other) {
            for (int i = 0; i < other.count; i++) {
                @SuppressWarnings("unchecked") K k = (K)other.entries[2 * i];
                @SuppressWarnings("unchecked") V v = (V)other.entries[2 * i + 1];
                put(k, v);
            }
            return;
        }
        for (Map.Entry<? extends K, ? extends V> e : m.entrySet()) put(e.getKey(), e.getValue());
    }

    @Override @SuppressWarnings("unchecked")
    public V remove(Object key) {
        int i = indexOf(key);
        if (i < 0) return null;
        V old = (V)entries[2 * i + 1];
        removeAt(i);
        return old;
    }

    @Override public boolean remove(Object key, Object value) {
        int i = indexOf(key);
        if (i < 0 || !Objects.equals(entries[2 * i + 1], value)) return false;
        removeAt(i);
        return true;
    }

    @Override public void clear() {
        if (count != 0) Arrays.fill(entries, 0, count * 2, null);
        count = 0;
    }

    @Override @SuppressWarnings("unchecked")
    public void forEach(BiConsumer<? super K, ? super V> action) {
        Objects.requireNonNull(action);
        for (int i = 0; i < count; i++) action.accept((K)entries[2 * i], (V)entries[2 * i + 1]);
    }

    @Override public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof Map<?, ?> m) || m.size() != count) return false;
        for (int i = 0; i < count; i++) {
            Object k = entries[2 * i];
            Object v = entries[2 * i + 1];
            if (v == null) {
                if (m.get(k) != null || !m.containsKey(k)) return false;
            } else if (!v.equals(m.get(k))) {
                return false;
            }
        }
        return true;
    }

    @Override public int hashCode() {
        int h = 0;
        for (int i = 0; i < count; i++) {
            h += Objects.hashCode(entries[2 * i]) ^ Objects.hashCode(entries[2 * i + 1]);
        }
        return h;
    }

    @Override public Object clone() {
        var copy = new ScratchMap<K, V>();
        if (count > 0) {
            copy.entries = entries.clone();
            copy.count = count;
        }
        return copy;
    }

    @SuppressWarnings("unchecked")
    void copyKeysTo(ScratchSet<? super K> target) {
        for (int i = 0; i < count; i++) target.add((K)entries[2 * i]);
    }

    @Override public Set<K> keySet() {
        if (keyView == null) keyView = new KeySet();
        return keyView;
    }

    @Override public Collection<V> values() {
        if (valueView == null) valueView = new Values();
        return valueView;
    }

    @Override public Set<Map.Entry<K, V>> entrySet() {
        if (entryView == null) entryView = new EntrySet();
        return entryView;
    }

    final class KeySet extends AbstractSet<K> {
        ScratchMap<K, V> owner() { return ScratchMap.this; }
        @Override public int size() { return count; }
        @Override public boolean contains(Object o) { return containsKey(o); }
        @Override public boolean remove(Object o) {
            int i = indexOf(o);
            if (i < 0) return false;
            removeAt(i);
            return true;
        }
        @Override public void clear() { ScratchMap.this.clear(); }
        @Override public Iterator<K> iterator() {
            return new Iterator<>() {
                int i;
                boolean removable;
                @Override public boolean hasNext() { return i < count; }
                @Override @SuppressWarnings("unchecked") public K next() {
                    if (i >= count) throw new NoSuchElementException();
                    removable = true;
                    return (K)entries[2 * (i++)];
                }
                @Override public void remove() {
                    if (!removable) throw new IllegalStateException();
                    removable = false;
                    removeAt(--i);
                }
            };
        }
    }

    private final class Values extends AbstractCollection<V> {
        @Override public int size() { return count; }
        @Override public boolean contains(Object o) { return containsValue(o); }
        @Override public void clear() { ScratchMap.this.clear(); }
        @Override public Iterator<V> iterator() {
            return new Iterator<>() {
                int i;
                boolean removable;
                @Override public boolean hasNext() { return i < count; }
                @Override @SuppressWarnings("unchecked") public V next() {
                    if (i >= count) throw new NoSuchElementException();
                    removable = true;
                    return (V)entries[2 * (i++) + 1];
                }
                @Override public void remove() {
                    if (!removable) throw new IllegalStateException();
                    removable = false;
                    removeAt(--i);
                }
            };
        }
    }

    private final class EntrySet extends AbstractSet<Map.Entry<K, V>> {
        @Override public int size() { return count; }
        @Override public boolean contains(Object o) {
            if (!(o instanceof Map.Entry<?, ?> e)) return false;
            int i = indexOf(e.getKey());
            return i >= 0 && Objects.equals(entries[2 * i + 1], e.getValue());
        }
        @Override public boolean remove(Object o) {
            return o instanceof Map.Entry<?, ?> e && ScratchMap.this.remove(e.getKey(), e.getValue());
        }
        @Override public void clear() { ScratchMap.this.clear(); }
        @Override public Iterator<Map.Entry<K, V>> iterator() {
            return new Iterator<>() {
                int i;
                boolean removable;
                @Override public boolean hasNext() { return i < count; }
                @Override @SuppressWarnings("unchecked") public Map.Entry<K, V> next() {
                    if (i >= count) throw new NoSuchElementException();
                    removable = true;
                    int idx = i++;
                    return new AbstractMap.SimpleImmutableEntry<>((K)entries[2 * idx], (V)entries[2 * idx + 1]);
                }
                @Override public void remove() {
                    if (!removable) throw new IllegalStateException();
                    removable = false;
                    removeAt(--i);
                }
            };
        }
    }
}

