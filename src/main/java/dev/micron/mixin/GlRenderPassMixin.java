package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlRenderPass;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.micron.render.ReusablePass;
import dev.micron.render.ScratchMap;
import dev.micron.render.ScratchSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlRenderPass.class)
abstract class GlRenderPassMixin implements ReusablePass {
    @Shadow private boolean closed;
    @Shadow protected GlRenderPipeline pipeline;
    @Shadow @Final protected GpuBuffer[] vertexBuffers;
    @Shadow protected GpuBuffer indexBuffer;
    @Shadow protected VertexFormat.IndexType indexType;
    @Shadow @Final private ScissorState scissorState;
    @Shadow @Final protected HashMap<String, GpuBufferSlice> uniforms;
    @Shadow @Final protected HashMap<String, ?> samplers;
    @Shadow @Mutable @Final protected Set<String> dirtyUniforms;
    @Shadow protected int pushedDebugGroups;

    @WrapOperation(method = "<init>", require = 0, at = @At(value = "NEW", target = "java/util/HashMap"))
    private HashMap<?, ?> micron$scratchMap(Operation<HashMap<?, ?>> original) {
        return new ScratchMap<>();
    }

    @WrapOperation(method = "<init>", require = 0, at = @At(value = "NEW", target = "java/util/HashSet"))
    private HashSet<?> micron$emptyHashSet(Operation<HashSet<?>> original) {
        return new HashSet<>(0);
    }

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void micron$dirtySet(CallbackInfo ci) {
        dirtyUniforms = new ScratchSet<>();
    }

    @Inject(method = "close", at = @At("RETURN"), require = 0)
    private void micron$onClose(CallbackInfo ci) {
        if (REUSABLE) micron$releaseRefs();
    }

    @Override public void micron$reset() {
        closed = false;
        indexType = VertexFormat.IndexType.INT;
        scissorState.disable();
        pushedDebugGroups = 0;
        micron$releaseRefs();
    }

    @Override public void micron$releaseRefs() {
        pipeline = null;
        for (int i = 0; i < vertexBuffers.length; i++) vertexBuffers[i] = null;
        indexBuffer = null;
        uniforms.clear();
        samplers.clear();
        dirtyUniforms.clear();
    }
}

