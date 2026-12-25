package dev.micron.render;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.util.EnumMap;
import java.util.function.Function;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import org.lwjgl.system.MemoryUtil;

public final class LayerBuffers extends EnumMap<ChunkSectionLayer, ByteBufferBuilder> {
    private final Function<ChunkSectionLayer, ByteBufferBuilder> factory;
    private boolean closed;

    public LayerBuffers(Function<ChunkSectionLayer, ByteBufferBuilder> factory) {
        super(ChunkSectionLayer.class);
        this.factory = factory;
    }

    // Minimize max(C/P, B/C) for page multiples C, with a hard ceiling at the original B.
    public static int initial(int bytes) {
        int page = MemoryUtil.PAGE_SIZE;
        if (page <= 0 || bytes <= page) return bytes;
        long k = (long)Math.sqrt((double)bytes / page);
        long pages = k * (k + 1) * page >= bytes ? k : k + 1;
        return (int)Math.min(pages * page, bytes);
    }

    @Override public ByteBufferBuilder get(Object key) {
        ByteBufferBuilder buffer = super.get(key);
        if (buffer != null || !(key instanceof ChunkSectionLayer layer)) return buffer;
        return create(layer);
    }

    private synchronized ByteBufferBuilder create(ChunkSectionLayer layer) {
        ByteBufferBuilder existing = super.get(layer);
        if (existing != null) return existing;
        ByteBufferBuilder buffer = factory.apply(layer);
        if (closed) buffer.close();
        put(layer, buffer);
        return buffer;
    }

    public synchronized void markClosed() {
        closed = true;
    }
}
