package dev.micron.mixin;

import dev.micron.geometry.QuadCache;
import dev.micron.geometry.QuadPool;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.client.resources.model.ModelBakery$PartCacheImpl")
abstract class QuadCacheMixin implements QuadCache {
    @Unique private final QuadPool micron$pool = new QuadPool();

    @Override public BakedQuad micron$share(BakedQuad quad) {
        return micron$pool.share(quad);
    }
}
