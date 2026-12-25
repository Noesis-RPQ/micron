package dev.micron.mixin;

import dev.micron.geometry.QuadPool;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class ResourceTrimMixin {
    @Inject(method = "onResourceLoadFinished", at = @At("RETURN"), require = 0)
    private void micron$trimAfterReload(CallbackInfo ci) {
        QuadPool.clear();
    }
}
