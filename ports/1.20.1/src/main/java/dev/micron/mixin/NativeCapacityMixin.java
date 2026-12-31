package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.micron.render.LayerBuffers;
import java.util.stream.Collector;
import java.util.stream.Stream;
import net.minecraft.client.renderer.ChunkBufferBuilderPack;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkBufferBuilderPack.class)
abstract class NativeCapacityMixin {
    @WrapOperation(method = "<init>", require = 0, at = @At(value = "INVOKE",
        target = "Ljava/util/stream/Stream;collect(Ljava/util/stream/Collector;)Ljava/lang/Object;"))
    private Object micron$lazy(Stream<RenderType> stream, Collector<?, ?, ?> collector, Operation<Object> original) {
        if (((Object)this).getClass() == ChunkBufferBuilderPack.class) {
            return new LayerBuffers(RenderType.chunkBufferLayers().size());
        }
        return original.call(stream, collector);
    }
}
