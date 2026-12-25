package dev.micron.state;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

public final class StateLayout {
    private final List<? extends StateHolder<?, ?>> states;
    private final Axis[] axes;
    private final Reference2ObjectArrayMap<Property<?>, Comparable<?>> keys;

    private record Axis(Property<?> property, Comparable<?>[] choices, int shift, int mask, int stride) {
        int digit(int key) {
            return (key >>> shift) & mask;
        }
    }

    private StateLayout(List<? extends StateHolder<?, ?>> states, Axis[] axes) {
        this.states = states;
        this.axes = axes;
        this.keys = new Reference2ObjectArrayMap<>(axes.length);
        for (Axis a : axes) keys.put(a.property, a.choices[0]);
    }

    public static void compact(List<? extends StateHolder<?, ?>> states) {
        if (states.size() < 2 || states.size() > 65536) return;
        if (!(states.getFirst() instanceof StateRow first) || first.micron$neighbours() == null) return;
        var props = states.getFirst().getProperties().toArray(Property<?>[]::new);
        Axis[] axes = new Axis[props.length];
        int shift = 0, stride = 1;
        for (int j = props.length - 1; j >= 0; --j) {
            Property<?> p = props[j];
            if (!(p instanceof BooleanProperty || p instanceof IntegerProperty || p instanceof EnumProperty<?>)) return;
            Comparable<?>[] choices = p.getPossibleValues().toArray(Comparable<?>[]::new);
            if (choices.length < 2 || choices.length > 65536) return;
            int width = 32 - Integer.numberOfLeadingZeros(choices.length - 1);
            if (shift + width > 16 || !indexed(p)) return;
            axes[j] = new Axis(p, choices, shift, (1 << width) - 1, stride);
            stride *= choices.length;
            shift += width;
        }
        if (stride != states.size()) return;
        StateLayout layout = new StateLayout(states, axes);
        // Validate the entire Cartesian product before changing its first row.
        int[] keys = new int[stride];
        for (int row = 0; row < stride; ++row) {
            StateHolder<?, ?> state = states.get(row);
            if (!(state instanceof StateRow access)) return;
            int key = layout.encode(row);
            var transitions = access.micron$neighbours();
            if (transitions == null || !layout.matches(key, state.getValues(), transitions)) return;
            keys[row] = key;
        }
        for (int row = 0; row < stride; ++row) {
            ((StateRow)states.get(row)).micron$install(layout, keys[row], layout.keys);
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

    private boolean matches(int key, Map<Property<?>, Comparable<?>> values, Map<Property<?>, ?> neighbours) {
        if (values.size() != axes.length || neighbours == null || neighbours.size() != axes.length) return false;
        var order = values.keySet().iterator();
        for (Axis a : axes) {
            if (order.next() != a.property || values.get(a.property) != a.choices[a.digit(key)]) return false;
            if (!(neighbours.get(a.property) instanceof Object[] targets) || targets.length != a.choices.length) return false;
            for (int i = 0; i < targets.length; i++) {
                if (targets[i] != destination(key, a, i)) return false;
            }
        }
        return true;
    }

    private Object destination(int key, Axis a, int digit) {
        return states.get((key >>> 16) + (digit - a.digit(key)) * a.stride);
    }

    public Object change(int key, Property<?> property, int digit) {
        for (Axis a : axes) if (a.property == property) {
            if (digit < 0 || digit >= a.choices.length) throw new ArrayIndexOutOfBoundsException(digit);
            return destination(key, a, digit);
        }
        throw new NullPointerException("Missing neighbour property");
    }

    public Comparable<?> read(int key, Object property) {
        for (Axis a : axes) if (a.property == property) return a.choices[a.digit(key)];
        return null;
    }

    public Reference2ObjectArrayMap<Property<?>, Comparable<?>> export(int key) {
        var out = new Reference2ObjectArrayMap<Property<?>, Comparable<?>>(axes.length);
        for (Axis a : axes) out.put(a.property, a.choices[a.digit(key)]);
        return out;
    }
}
