package dev.micron.mixin;

import com.google.common.collect.ImmutableTable;
import com.google.common.collect.Table;
import dev.micron.state.StateLayout;
import dev.micron.state.StateRow;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.Map;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = StateHolder.class, priority = 1100)
abstract class StateHolderMixin implements StateRow {
    @Shadow @Final @Mutable private Reference2ObjectArrayMap<Property<?>, Comparable<?>> values;
    @Shadow private Table<Property<?>, Comparable<?>, ?> neighbours;
    @Unique private StateLayout micron$layout;
    @Unique private int micron$key;
    @Unique private volatile boolean micron$exported;

    @Override public Table<Property<?>, Comparable<?>, ?> micron$neighbours() {
        return neighbours != null && values != null && values.getClass() == Reference2ObjectArrayMap.class ? neighbours : null;
    }

    @Override public void micron$install(StateLayout layout, int key,
            Reference2ObjectArrayMap<Property<?>, Comparable<?>> keys) {
        micron$key = key;
        micron$layout = layout;
        values = keys;
        neighbours = ImmutableTable.of();
    }

    @Redirect(method = {"getValue", "getOptionalValue", "setValue", "trySetValue"}, require = 0,
        at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/Reference2ObjectArrayMap;get(Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
    private Object micron$read(@Coerce Map<?, ?> map, Object property) {
        if (micron$layout == null) return map.get(property);
        if (!micron$exported) return micron$layout.read(micron$key, property);
        Map<?, ?> exported = values;
        return exported.get(property);
    }

    @Redirect(method = {"setValue", "trySetValue"}, require = 0,
        at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Table;get(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
    private Object micron$change(Table<?, ?, ?> table, Object property, Object value) {
        return micron$layout != null ? micron$layout.change(micron$key, property, value) : table.get(property, value);
    }

    @Inject(method = "getValues", require = 0, at = @At("HEAD"))
    private void micron$expose(CallbackInfoReturnable<Map<Property<?>, Comparable<?>>> cir) {
        if (micron$layout != null && !micron$exported) micron$materialize();
    }

    @Unique private synchronized void micron$materialize() {
        if (micron$exported) return;
        values = micron$layout.export(micron$key);
        micron$exported = true;
    }
}
