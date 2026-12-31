package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import dev.micron.Compatibility;
import dev.micron.RewriteMemo;
import dev.micron.TypeGraph;
import java.util.Set;
import java.util.concurrent.Executor;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DataFixers.class)
abstract class DataFixersMixin {
    @WrapMethod(method = "createFixerUpper", require = 0)
    private static DataFixer micron$build(Set<DSL.TypeReference> types, Operation<DataFixer> original) {
        return TypeGraph.build(() -> original.call(types));
    }

    @WrapOperation(method = "createFixerUpper", require = 0, at = @At(value = "INVOKE",
        target = "Lcom/mojang/datafixers/DataFixerBuilder;buildOptimized(Ljava/util/Set;Ljava/util/concurrent/Executor;)Lcom/mojang/datafixers/DataFixer;",
        remap = false))
    private static DataFixer micron$optimize(DataFixerBuilder builder, Set<DSL.TypeReference> types,
            Executor executor, Operation<DataFixer> original) {
        if (!Compatibility.disabled("LazyDfu")) {
            return builder.buildUnoptimized();
        }
        RewriteMemo.Batch batch = RewriteMemo.beginBatch();
        return original.call(builder, types, batch.wrap(executor));
    }
}
