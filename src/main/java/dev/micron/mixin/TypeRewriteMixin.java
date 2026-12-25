package dev.micron.mixin;

import com.mojang.datafixers.RewriteResult;
import com.mojang.datafixers.TypeRewriteRule;
import com.mojang.datafixers.functions.PointFreeRule;
import com.mojang.datafixers.types.Type;
import dev.micron.RewriteMemo;
import java.util.Optional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Type.class, remap = false)
abstract class TypeRewriteMixin<A> {
    @Inject(method = "rewrite", at = @At("HEAD"), cancellable = true, require = 0)
    @SuppressWarnings("unchecked")
    private void micron$rewrite(TypeRewriteRule rule, PointFreeRule fRule,
            CallbackInfoReturnable<Optional<RewriteResult<A, ?>>> cir) {
        cir.setReturnValue(RewriteMemo.rewrite((Type<A>)(Object)this, rule, fRule));
    }
}
