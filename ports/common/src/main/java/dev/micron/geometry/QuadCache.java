package dev.micron.geometry;

import net.minecraft.client.resources.model.geometry.BakedQuad;

public interface QuadCache {
    BakedQuad micron$share(BakedQuad quad);
}
