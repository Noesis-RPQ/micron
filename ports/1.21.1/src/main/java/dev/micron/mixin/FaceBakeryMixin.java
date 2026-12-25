package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.micron.geometry.QuadPool;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.FaceBakery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FaceBakery.class)
abstract class FaceBakeryMixin {
    @ModifyReturnValue(method = "bakeQuad", at = @At("RETURN"), require = 0)
    private BakedQuad micron$reuse(BakedQuad quad) {
        return QuadPool.share(quad);
    }
}
