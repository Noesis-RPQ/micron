package dev.micron.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.client.renderer.RenderType;
import org.lwjgl.system.MemoryUtil;

public final class LayerBuffers extends Reference2ObjectArrayMap<RenderType, BufferBuilder> {
    public LayerBuffers(int capacity) {
        super(capacity);
    }

    public static int initial(int bytes) {
        int page = MemoryUtil.PAGE_SIZE;
        if (page <= 0 || bytes <= page) return bytes;
        long k = (long)Math.sqrt((double)bytes / page);
        long pages = k * (k + 1) * page >= bytes ? k : k + 1;
        return (int)Math.min(pages * page, bytes);
    }

    @Override public BufferBuilder get(Object key) {
        BufferBuilder buffer = super.get(key);
        if (buffer != null || !(key instanceof RenderType type)) return buffer;
        return create(type);
    }

    private synchronized BufferBuilder create(RenderType type) {
        BufferBuilder existing = super.get(type);
        if (existing != null) return existing;
        BufferBuilder buffer = new BufferBuilder(initial(type.bufferSize()));
        put(type, buffer);
        return buffer;
    }
}
