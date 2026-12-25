package dev.micron.state;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

public final class StateLayout {
    private final List<? extends StateHolder<?, ?>> states;
    private final Axis[] axes;

    private record Axis(Property<?> property, Comparable<?>[] choices, int shift, int mask, int stride) {
        int digit(int key) {
            return (key >>> shift) & mask;
        }
    }

    private StateLayout(List<? extends StateHolder<?, ?>> states, Axis[] axes) {
        this.states = states;
        this.axes = axes;
    }

    public static void compact(List<? extends StateHolder<?, ?>> states) {
        if (states.size() < 2 || states.size() > 65536) return;
        if (!(states.get(0) instanceof StateRow first)) return;
        Property<?>[] keys = first.micron$keys();
        if (keys == null || keys.length == 0) return;

        Axis[] axes = new Axis[keys.length];
        int stride = 1, shift = 0;
        for (int i = keys.length - 1; i >= 0; --i) {
            Property<?> p = keys[i];
            if (!(p instanceof BooleanProperty || p instanceof IntegerProperty || p instanceof EnumProperty<?>)) return;
            if (!indexed(p)) return;
            Comparable<?>[] choices = p.getPossibleValues().toArray(Comparable[]::new);
            int width = 32 - Integer.numberOfLeadingZeros(choices.length - 1);
            if (choices.length < 2 || shift + width > 16 || stride > states.size() / choices.length) return;
            axes[i] = new Axis(p, choices, shift, (1 << width) - 1, stride);
            stride *= choices.length;
            shift += width;
        }
        if (stride != states.size()) return;

        StateLayout layout = new StateLayout(states, axes);
        // Validate the entire Cartesian product before changing its first row.
        int[] encoded = new int[stride];
        for (int row = 0; row < stride; ++row) {
            if (!(states.get(row) instanceof StateRow access)) return;
            int key = layout.encode(row);
            if (!layout.matches(key, access.micron$keys(), access.micron$values(), access.micron$neighbors())) {
                return;
            }
            encoded[row] = key;
        }
        for (int row = 0; row < stride; ++row) {
            ((StateRow)states.get(row)).micron$install(layout, encoded[row]);
        }
    }

    private static <T extends Comparable<T>> boolean indexed(Property<T> p) {
        int i = 0;
        for (T value : p.getPossibleValues()) if (p.getInternalIndex(value) != i++) return false;
        return true;
    }

    // High 16 bits are the vanilla list index, low 16 hold the property digits.
    private int encode(int row) {
        int key = row << 16;
        for (Axis a : axes) key |= (row / a.stride % a.choices.length) << a.shift;
        return key;
    }

    private boolean matches(int key, Property<?>[] keys, Comparable<?>[] values, Object[][] neighbors) {
        if (keys == null || values == null || neighbors == null) return false;
        if (keys.length != axes.length || values.length != axes.length || neighbors.length != axes.length) return false;
        for (int i = 0; i < axes.length; i++) {
            Axis a = axes[i];
            if (keys[i] != a.property || values[i] != a.choices[a.digit(key)]) return false;
            Object[] targets = neighbors[i];
            if (targets == null || targets.length != a.choices.length) return false;
            for (int j = 0; j < targets.length; j++) {
                if (targets[j] != destination(key, a, j)) return false;
            }
        }
        return true;
    }

    private Object destination(int key, Axis a, int digit) {
        return states.get((key >>> 16) + (digit - a.digit(key)) * a.stride);
    }

    public Object changeAt(int key, int index, int digit) {
        Axis a = axes[index];
        if (digit < 0 || digit >= a.choices.length) throw new ArrayIndexOutOfBoundsException(digit);
        return destination(key, a, digit);
    }

    public Comparable<?> read(int key, Object property) {
        for (Axis a : axes) if (a.property == property) return a.choices[a.digit(key)];
        return null;
    }

    public Stream<Property.Value<?>> stream(int key) {
        return IntStream.range(0, axes.length).mapToObj(i -> valueOf(axes[i], key));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Property.Value<?> valueOf(Axis a, int key) {
        return ((Property)a.property).value(a.choices[a.digit(key)]);
    }
}
