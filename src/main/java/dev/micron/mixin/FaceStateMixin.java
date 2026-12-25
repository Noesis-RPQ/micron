package dev.micron.mixin;

import dev.micron.geometry.FaceIndex;
import dev.micron.geometry.IndexedFaces;
import dev.micron.geometry.ShapePool;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class FaceStateMixin implements IndexedFaces {
    @Shadow private VoxelShape[] occlusionShapesByFace;
    @Unique private long micron$codes;

    @Inject(method = "initCache", at = @At("RETURN"))
    private void micron$index(CallbackInfo ci) {
        if (occlusionShapesByFace != null) occlusionShapesByFace = ShapePool.internFaces(occlusionShapesByFace);
        micron$codes = FaceIndex.pack(occlusionShapesByFace);
    }

    @Override public int micron$face(int side) {
        return (int)(micron$codes >>> (side * 10)) & 1023;
    }
}

