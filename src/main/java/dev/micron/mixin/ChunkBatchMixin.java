package dev.micron.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.micron.render.ChunkBatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Util;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LevelRenderer.class, priority = 1100)
abstract class ChunkBatchMixin {
    @Unique private ChunkBatch micron$batch;

    @Inject(method = "prepareChunkRenders", at = @At(value = "INVOKE",
        target = "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;listIterator(I)Lit/unimi/dsi/fastutil/objects/ObjectListIterator;", remap = false, ordinal = 0), cancellable = true, require = 0)
    private void micron$prepare(Matrix4fc camera, double x, double y, double z,
            CallbackInfoReturnable<ChunkSectionsToRender> ci) {
        if (micron$batch == null) micron$batch = new ChunkBatch();
        var visible = ((LevelRenderer)(Object)this).getVisibleSections();
        var atlas = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
        ci.setReturnValue(micron$batch.prepare(visible, camera, atlas, Util::getMillis,
            infos -> RenderSystem.getDynamicUniforms().writeChunkSections(infos)));
    }

    @Inject(method = {"setLevel", "allChanged", "close"}, at = @At("HEAD"), require = 0)
    private void micron$drop(CallbackInfo ci) {
        micron$batch = null;
    }
}
