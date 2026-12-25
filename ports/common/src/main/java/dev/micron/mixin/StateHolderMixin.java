package dev.micron.mixin;

import dev.micron.state.StateLayout;
import dev.micron.state.StateRow;
import java.util.stream.Stream;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StateHolder.class)
abstract class StateHolderMixin<O, S> implements StateRow {
    @Shadow @Final protected O owner;
    @Shadow @Final private Property<?>[] propertyKeys;
    @Shadow @Mutable @Final private Comparable<?>[] propertyValues;
    @Shadow private S[][] neighbors;

    @Unique private StateLayout micron$layout;
    @Unique private int micron$key;

    @Override public Property<?>[] micron$keys() {
        return propertyKeys;
    }

    @Override public Comparable<?>[] micron$values() {
        return propertyValues;
    }

    @Override public Object[][] micron$neighbors() {
        return neighbors;
    }

    @Override public void micron$install(StateLayout layout, int key) {
        micron$layout = layout;
        micron$key = key;
        propertyValues = null;
        neighbors = null;
    }

    @Inject(method = "getNullableValue", require = 0, at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("unchecked")
    private <T extends Comparable<T>> void micron$read(Property<T> property, CallbackInfoReturnable<T> cir) {
        if (micron$layout != null) {
            Comparable<?> v = micron$layout.read(micron$key, property);
            cir.setReturnValue(v == null ? null : property.getValueClass().cast(v));
        }
    }

    @Inject(method = "setValueInternal", require = 0, at = @At("HEAD"), cancellable = true)
    private <T extends Comparable<T>, V extends T> void micron$change(
            Property<T> property, int index, V value, CallbackInfoReturnable<Object> cir) {
        if (micron$layout == null) return;
        int digit = property.getInternalIndex(value);
        if (digit < 0) {
            throw new IllegalArgumentException("Cannot set property " + property + " to " + value
                + " on " + owner + ", it is not an allowed value");
        }
        cir.setReturnValue(micron$layout.changeAt(micron$key, index, digit));
    }

    @Inject(method = "getValues", require = 0, at = @At("HEAD"), cancellable = true)
    private void micron$expose(CallbackInfoReturnable<Stream<Property.Value<?>>> cir) {
        if (micron$layout != null) cir.setReturnValue(micron$layout.stream(micron$key));
    }
}
