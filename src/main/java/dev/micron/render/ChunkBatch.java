package dev.micron.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderPass.Draw;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.minecraft.client.renderer.DynamicUniforms.ChunkSectionInfo;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.SectionBuffers;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class ChunkBatch {
    private static final ChunkSectionLayer[] LAYERS = ChunkSectionLayer.values();
    private final ArrayList<Binding> bindings = new ArrayList<>();
    private EnumMap<ChunkSectionLayer, List<Draw<GpuBufferSlice[]>>> previous = new EnumMap<>(ChunkSectionLayer.class);
    private int lastCount;

    // A command stores only the slot, never a slice from a previous frame.
    private record Binding(int slot) implements BiConsumer<GpuBufferSlice[], RenderPass.UniformUploader> {
        @Override public void accept(GpuBufferSlice[] current, RenderPass.UniformUploader uploader) {
            uploader.upload("ChunkSection", current[slot]);
        }
    }

    public ChunkSectionsToRender prepare(List<RenderSection> visible, Matrix4fc camera, GpuTextureView atlas,
            LongSupplier clock, Function<ChunkSectionInfo[], GpuBufferSlice[]> upload) {
        var draws = new EnumMap<ChunkSectionLayer, List<Draw<GpuBufferSlice[]>>>(ChunkSectionLayer.class);
        for (var layer : LAYERS) {
            var prior = previous.get(layer);
            draws.put(layer, new ArrayList<>(prior == null ? 0 : prior.size() + 4));
        }
        var matrix = new Matrix4f(camera);
        int width = atlas.getWidth(0), height = atlas.getHeight(0), maxIndices = 0;
        // On a stable frame this is already the exact array the uploader needs.
        // The uploader may retain it, so never mutate an array from a previous frame.
        var infos = new ChunkSectionInfo[lastCount];
        int count = 0;
        for (int i = 0, size = visible.size(); i < size; i++) {
            var section = visible.get(i);
            var mesh = section.getSectionMesh();
            var pos = section.getRenderOrigin();
            long now = clock.getAsLong();
            int slot = -1;
            for (var layer : LAYERS) {
                var buffers = mesh.getBuffers(layer);
                if (buffers == null) continue;
                if (slot < 0) {
                    slot = count++;
                    if (slot == infos.length) infos = Arrays.copyOf(infos, size);
                    if (slot == bindings.size()) bindings.add(new Binding(slot));
                    infos[slot] = new ChunkSectionInfo(matrix, pos.getX(), pos.getY(), pos.getZ(),
                        section.getVisibility(now), width, height);
                }
                if (buffers.getIndexBuffer() == null) maxIndices = Math.max(maxIndices, buffers.getIndexCount());
                var current = draws.get(layer);
                current.add(command(previous.get(layer), current.size(), buffers, bindings.get(slot)));
            }
        }
        var slices = upload.apply(count == infos.length ? infos : Arrays.copyOf(infos, count));
        previous = draws;
        lastCount = count;
        return new ChunkSectionsToRender(atlas, draws, maxIndices, slices);
    }

    private static Draw<GpuBufferSlice[]> command(List<Draw<GpuBufferSlice[]>> prior, int index,
            SectionBuffers buffers, Binding binding) {
        var vertex = buffers.getVertexBuffer();
        var indices = buffers.getIndexBuffer();
        var type = indices == null ? null : buffers.getIndexType();
        int count = buffers.getIndexCount();
        if (prior != null && index < prior.size()) {
            var old = prior.get(index);
            if (old.vertexBuffer() == vertex && old.indexBuffer() == indices && old.indexType() == type
                    && old.indexCount() == count && old.uniformUploaderConsumer() == binding) return old;
        }
        return new Draw<>(0, vertex, indices, type, 0, count, binding);
    }
}
