package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixerBuilder;
import dev.micron.Compatibility;
import dev.micron.RewriteMemo;
import dev.micron.TypeGraph;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.util.datafix.DataFixers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DataFixers.class)
abstract class DataFixersMixin {
    @WrapMethod(method = "createFixerUpper", require = 0)
    private static DataFixerBuilder.Result micron$build(Operation<DataFixerBuilder.Result> original) {
        return TypeGraph.build(() -> original.call());
    }

    @Inject(method = "optimize", at = @At("HEAD"), cancellable = true, require = 0)
    private static void micron$lazyOptimize(Set<DSL.TypeReference> types,
            CallbackInfoReturnable<CompletableFuture<?>> cir) {
        if (!Compatibility.disabled("LazyDfu")) {
            cir.setReturnValue(CompletableFuture.completedFuture(null));
        }
    }

    @WrapOperation(method = "optimize", require = 0, at = @At(value = "INVOKE", remap = false,
        target = "Lcom/mojang/datafixers/DataFixerBuilder$Result;optimize(Ljava/util/Set;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<?> micron$optimize(DataFixerBuilder.Result result,
            Set<DSL.TypeReference> types, Executor executor, Operation<CompletableFuture<?>> original) {
        RewriteMemo.Batch batch = RewriteMemo.beginBatch();
        return RewriteMemo.attach(original.call(result, types, batch.wrap(executor)), batch);
    }
}


