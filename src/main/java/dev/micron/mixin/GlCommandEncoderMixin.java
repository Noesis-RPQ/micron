package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlRenderPass;
import dev.micron.render.ReusablePass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlCommandEncoder.class)
abstract class GlCommandEncoderMixin {
    @Unique private GlRenderPass micron$flatPass;
    @Unique private GlRenderPass micron$depthPass;

    // GlCommandEncoder enforces at most one live GlRenderPass at a time (inRenderPass).
    @WrapOperation(method = "createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/textures/GpuTextureView;Ljava/util/OptionalInt;Lcom/mojang/blaze3d/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/blaze3d/systems/RenderPass;",
        require = 0, at = @At(value = "NEW", target = "com/mojang/blaze3d/opengl/GlRenderPass"))
    private GlRenderPass micron$reusePass(GlCommandEncoder encoder, boolean hasDepth,
            Operation<GlRenderPass> original) {
        if (!ReusablePass.REUSABLE || ((Object)this).getClass() != GlCommandEncoder.class) {
            return original.call(encoder, hasDepth);
        }
        GlRenderPass cached = hasDepth ? micron$depthPass : micron$flatPass;
        if (cached == null) {
            cached = original.call(encoder, hasDepth);
            if (cached.getClass() == GlRenderPass.class) {
                if (hasDepth) micron$depthPass = cached;
                else micron$flatPass = cached;
            }
            return cached;
        }
        ((ReusablePass)cached).micron$reset();
        return cached;
    }
}
