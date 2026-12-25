package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.micron.geometry.QuadCache;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.resources.model.ModelBaker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FaceBakery.class)
abstract class FaceBakeryMixin {
    @ModifyReturnValue(method = "bakeQuad", at = @At("RETURN"))
    private static BakedQuad micron$reuse(BakedQuad quad, ModelBaker.PartCache cache) {
        return cache instanceof QuadCache pool ? pool.micron$share(quad) : quad;
    }
}
