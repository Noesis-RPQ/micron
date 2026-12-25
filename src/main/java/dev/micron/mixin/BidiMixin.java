package dev.micron.mixin;

import dev.micron.render.BidiFast;
import net.minecraft.client.resources.language.FormattedBidiReorder;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FormattedBidiReorder.class)
abstract class BidiMixin {
    @Inject(method = "reorder", at = @At("HEAD"), cancellable = true, require = 0)
    private static void micron$ltrFast(FormattedText text, boolean defaultRightToLeft,
            CallbackInfoReturnable<FormattedCharSequence> cir) {
        if (defaultRightToLeft) return;
        FormattedCharSequence fast = BidiFast.tryLtr(text);
        if (fast != null) cir.setReturnValue(fast);
    }
}
