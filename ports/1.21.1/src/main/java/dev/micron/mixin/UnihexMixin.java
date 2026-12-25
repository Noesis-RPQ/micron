package dev.micron.mixin;

import com.mojang.blaze3d.font.GlyphInfo;
import dev.micron.font.UnihexAtlas;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(UnihexProvider.class)
abstract class UnihexMixin {
    @Shadow @Mutable @Final private CodepointMap<UnihexProvider.Glyph> glyphs;
    @Unique private UnihexAtlas micron$atlas;

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void micron$compact(CodepointMap<UnihexProvider.Glyph> source, CallbackInfo ci) {
        UnihexAtlas compact = UnihexAtlas.compact(source);
        if (compact != null) {
            micron$atlas = compact;
            glyphs = new CodepointMap<>(UnihexProvider.Glyph[]::new, UnihexProvider.Glyph[][]::new);
        }
    }

    @Inject(method = "getGlyph", at = @At("HEAD"), cancellable = true, require = 0)
    private void micron$glyph(int codePoint, CallbackInfoReturnable<GlyphInfo> cir) {
        if (micron$atlas != null) cir.setReturnValue(micron$atlas.get(codePoint));
    }

    @Inject(method = "getSupportedGlyphs", at = @At("HEAD"), cancellable = true, require = 0)
    private void micron$supported(CallbackInfoReturnable<IntSet> cir) {
        if (micron$atlas != null) cir.setReturnValue(micron$atlas.supportedGlyphs());
    }
}
