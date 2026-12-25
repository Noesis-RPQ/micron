package dev.micron.geometry;

import net.minecraft.client.renderer.block.model.BakedQuad;

public interface QuadCache {
    BakedQuad micron$share(BakedQuad quad);
}
