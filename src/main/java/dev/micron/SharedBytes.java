package dev.micron;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReferenceArray;

final class SharedBytes {
    static final boolean ENABLED = !Compatibility.disabled("Sharing");
    private final AtomicReferenceArray<WeakReference<byte[]>> entries;

    SharedBytes(int bits) {
        entries = new AtomicReferenceArray<>(1 << bits);
    }

    // Nobody may write to a published array. Borrowed input is copied on a miss.
    byte[] intern(byte[] input, boolean borrowed) {
        return intern(input, input.length, Arrays.hashCode(input), borrowed);
    }

    // The encoder computes its hash while scanning runs. Never publish its reusable buffer.
    byte[] internPrefix(byte[] buffer, int length, int hash) {
        return intern(buffer, length, hash, true);
    }

    private byte[] intern(byte[] input, int length, int hash, boolean borrowed) {
        int h = hash * 0x9e3779b9;
        int mask = entries.length() - 1;
        int home = (h ^ (h >>> 16)) & mask;
        int free = -1;
        WeakReference<byte[]> previous = null;
        for (int k = 0; k < 8; k++) {
            int slot = (home + k) & mask;
            WeakReference<byte[]> ref = entries.get(slot);
            if (ref == null) {
                if (free < 0) free = slot;
                break;
            }
            byte[] value = ref.get();
            if (value != null && value.length == length
                    && Arrays.equals(value, 0, length, input, 0, length)) return value;
            if (value == null && free < 0) {
                free = slot;
                previous = ref;
            }
        }
        byte[] owned = borrowed ? Arrays.copyOf(input, length) : input;
        // A collision or concurrent insertion can only cost a sharing opportunity.
        if (free >= 0) entries.compareAndSet(free, previous, new WeakReference<>(owned));
        return owned;
    }
}
