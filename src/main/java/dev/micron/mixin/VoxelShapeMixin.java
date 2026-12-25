package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.micron.geometry.ShapePool;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VoxelShape.class)
abstract class VoxelShapeMixin {
    @ModifyReturnValue(method = "calculateFace", at = @At("RETURN"), require = 0)
    private VoxelShape micron$internFace(VoxelShape face) {
        return ShapePool.intern(face);
    }
}
