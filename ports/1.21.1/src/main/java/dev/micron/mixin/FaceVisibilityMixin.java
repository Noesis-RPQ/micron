package dev.micron.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.micron.geometry.FaceIndex;
import dev.micron.geometry.IndexedFaces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
abstract class FaceVisibilityMixin {
    @Inject(method = "shouldRenderFace", cancellable = true, require = 0, at = @At(value = "NEW",
        target = "net/minecraft/world/level/block/Block$BlockStatePairKey"))
    private static void micron$visible(BlockState first, BlockGetter level, BlockPos pos, Direction side,
            BlockPos otherPos, CallbackInfoReturnable<Boolean> cir, @Local(ordinal = 1) BlockState second) {
        int a = ((IndexedFaces)first).micron$face(side.ordinal());
        int b = ((IndexedFaces)second).micron$face(side.getOpposite().ordinal());
        if (a != 0 && b != 0) cir.setReturnValue(FaceIndex.visible(a, b));
    }
}
