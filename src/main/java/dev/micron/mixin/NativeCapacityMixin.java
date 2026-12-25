package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import dev.micron.render.LayerBuffers;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionBufferBuilderPack.class)
abstract class NativeCapacityMixin {
    @Shadow @Final private Map<ChunkSectionLayer, ByteBufferBuilder> buffers;

    // Only buffer(layer) requests storage. clear, discard and close visit existing buffers.
    @WrapOperation(method = "<init>", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/Util;makeEnumMap(Ljava/lang/Class;Ljava/util/function/Function;)Ljava/util/Map;"))
    private Map<ChunkSectionLayer, ByteBufferBuilder> micron$layers(Class<ChunkSectionLayer> type,
            Function<ChunkSectionLayer, ByteBufferBuilder> factory, Operation<Map<ChunkSectionLayer, ByteBufferBuilder>> original) {
        return type == ChunkSectionLayer.class && ((Object)this).getClass() == SectionBufferBuilderPack.class
            ? new LayerBuffers(factory) : original.call(type, factory);
    }

    @ModifyArg(method = "*", index = 0, require = 0, at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/ByteBufferBuilder;<init>(I)V"))
    private static int micron$initialCapacity(int bytes) {
        return LayerBuffers.initial(bytes);
    }

    @Inject(method = "close", at = @At("HEAD"), require = 0)
    private void micron$closed(CallbackInfo ci) {
        if (buffers instanceof LayerBuffers layers) layers.markClosed();
    }
}
