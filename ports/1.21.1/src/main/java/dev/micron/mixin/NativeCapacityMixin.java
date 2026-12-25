package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import dev.micron.render.LayerBuffers;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionBufferBuilderPack.class)
abstract class NativeCapacityMixin {
    @Shadow @Final private Map<RenderType, ByteBufferBuilder> buffers;

    @WrapOperation(method = "<init>", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/Util;make(Ljava/lang/Object;Ljava/util/function/Consumer;)Ljava/lang/Object;"))
    private <T> T micron$lazyLayers(T map, Consumer<? super T> initializer, Operation<T> original) {
        if (((Object)this).getClass() == SectionBufferBuilderPack.class) {
            @SuppressWarnings("unchecked")
            T lazy = (T)new LayerBuffers(4);
            return lazy;
        }
        return original.call(map, initializer);
    }

    @Inject(method = "close", at = @At("HEAD"), require = 0)
    private void micron$closed(CallbackInfo ci) {
        if (buffers instanceof LayerBuffers layers) layers.markClosed();
    }
}
