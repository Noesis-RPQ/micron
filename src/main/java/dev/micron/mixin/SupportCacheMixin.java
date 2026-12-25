package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.micron.geometry.ShapePool;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
abstract class SupportCacheMixin {
    @Unique private static final Int2ObjectOpenHashMap<boolean[]> micron$patterns = new Int2ObjectOpenHashMap<>();
    @Shadow @Mutable @Final private boolean[] faceSturdy;

    @ModifyExpressionValue(method = "<init>", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/Block;getCollisionShape(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape micron$internCollisionShape(VoxelShape shape) {
        return ShapePool.intern(shape);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void micron$share(BlockState state, CallbackInfo ci) {
        if (faceSturdy == null || faceSturdy.length >= Integer.SIZE) return;
        // One length sentinel and one bit per (direction, support type).
        int mask = 1 << faceSturdy.length;
        for (int i = 0; i < faceSturdy.length; ++i) if (faceSturdy[i]) mask |= 1 << i;
        synchronized (micron$patterns) {
            boolean[] first = micron$patterns.putIfAbsent(mask, faceSturdy);
            if (first != null) faceSturdy = first;
        }
    }
}

