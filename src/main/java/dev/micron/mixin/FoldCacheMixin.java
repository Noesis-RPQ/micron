package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.micron.FoldCache;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.mojang.datafixers.functions.Fold", remap = false)
abstract class FoldCacheMixin {
    // DFU 8-10 and 11 number the same synthetic evaluation method differently.
    // DFU still supplies its exact (IntFunction, index) key and mapping function.
    @ModifyExpressionValue(method = {
        "lambda$eval$2(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Ljava/lang/Object;",
        "lambda$eval$1(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Ljava/lang/Object;"
    }, at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
        target = "Lcom/mojang/datafixers/functions/Fold;HMAP_APPLY_CACHE:Ljava/util/Map;"), require = 0)
    private Map<?, ?> micron$appliedFolds(Map<?, ?> original) {
        return FoldCache.applied(original);
    }
}
