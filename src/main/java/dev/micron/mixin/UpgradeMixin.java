package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixerUpper;
import com.mojang.serialization.Dynamic;
import dev.micron.FoldCache;
import dev.micron.TypeGraph;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = DataFixerUpper.class, remap = false)
abstract class UpgradeMixin {
    @WrapMethod(method = "update", require = 0)
    private <T> Dynamic<T> micron$upgrade(DSL.TypeReference type, Dynamic<T> data, int from, int to,
            Operation<Dynamic<T>> original) {
        if (from >= to) return original.call(type, data, from, to);
        boolean outer = FoldCache.enter();
        try {
            return TypeGraph.convert(() -> original.call(type, data, from, to));
        } finally {
            if (outer) FoldCache.leave();
        }
    }
}
