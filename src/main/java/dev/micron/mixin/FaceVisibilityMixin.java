package dev.micron.mixin;

import dev.micron.geometry.FaceIndex;
import dev.micron.geometry.IndexedFaces;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
abstract class FaceVisibilityMixin {
    // Leave full/empty neighbours and skipRendering in their original order.
    @Inject(method = "shouldRenderFace", cancellable = true, at = @At(value = "NEW",
        target = "net/minecraft/world/level/block/Block$ShapePairKey"))
    private static void micron$visible(BlockState first, BlockState second, Direction side,
            CallbackInfoReturnable<Boolean> cir) {
        int a = ((IndexedFaces)first).micron$face(side.ordinal());
        int b = ((IndexedFaces)second).micron$face(side.getOpposite().ordinal());
        if (a != 0 && b != 0) cir.setReturnValue(FaceIndex.visible(a,b));
    }
}
