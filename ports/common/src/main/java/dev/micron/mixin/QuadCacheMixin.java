package dev.micron.mixin;

import dev.micron.geometry.QuadCache;
import dev.micron.geometry.QuadPool;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.client.resources.model.ModelBakery$InternerImpl")
abstract class QuadCacheMixin implements QuadCache {
    @Unique private final QuadPool micron$pool = new QuadPool();

    @Override public BakedQuad micron$share(BakedQuad quad) {
        return micron$pool.share(quad);
    }
}
