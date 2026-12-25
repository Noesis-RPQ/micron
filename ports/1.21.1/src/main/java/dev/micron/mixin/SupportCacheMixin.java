package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.micron.StateCachePool;
import dev.micron.geometry.FaceIndex;
import dev.micron.geometry.IndexedFaces;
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
abstract class SupportCacheMixin implements IndexedFaces, StateCachePool.Entry {
    @Unique private static final Int2ObjectOpenHashMap<boolean[]> micron$patterns = new Int2ObjectOpenHashMap<>(32);
    @Shadow @Final protected boolean solidRender;
    @Shadow @Final boolean propagatesSkylightDown;
    @Shadow @Final int lightBlock;
    @Shadow @Final protected VoxelShape collisionShape;
    @Shadow @Final protected boolean largeCollisionShape;
    @Shadow @Final protected boolean isCollisionShapeFullBlock;
    @Shadow @Final @Mutable private boolean[] faceSturdy;
    @Shadow @Final @Mutable VoxelShape[] occlusionShapes;
    @Unique private long micron$codes;

    @ModifyExpressionValue(method = "<init>", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/Block;getCollisionShape(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape micron$internCollisionShape(VoxelShape shape) {
        return ShapePool.intern(shape);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void micron$share(BlockState state, CallbackInfo ci) {
        if (occlusionShapes != null) {
            occlusionShapes = ShapePool.internFaces(occlusionShapes);
            micron$codes = FaceIndex.pack(occlusionShapes);
        }
        if (faceSturdy == null || faceSturdy.length > 30) return;
        int mask = 1 << faceSturdy.length;
        for (int i = 0; i < faceSturdy.length; ++i) if (faceSturdy[i]) mask |= 1 << i;
        synchronized (micron$patterns) {
            boolean[] first = micron$patterns.putIfAbsent(mask, faceSturdy);
            if (first != null) faceSturdy = first;
        }
    }

    @Override public int micron$face(int side) {
        return (int)(micron$codes >>> (side * 10)) & 1023;
    }

    @Override public int micron$cacheHash() {
        int flags = (solidRender ? 1 : 0) | (propagatesSkylightDown ? 2 : 0)
            | (largeCollisionShape ? 4 : 0) | (isCollisionShapeFullBlock ? 8 : 0);
        int hash = 31 * flags + lightBlock;
        hash = 31 * hash + Long.hashCode(micron$codes);
        hash = 31 * hash + System.identityHashCode(collisionShape);
        hash = 31 * hash + System.identityHashCode(occlusionShapes);
        return 31 * hash + System.identityHashCode(faceSturdy);
    }

    @Override public boolean micron$sameCache(StateCachePool.Entry entry) {
        // Both objects have the exact transformed Cache class. Identity is sufficient for
        // shared arrays and shapes, and conservatively rejects any unrecognized shape.
        SupportCacheMixin other = (SupportCacheMixin)entry;
        return solidRender == other.solidRender && propagatesSkylightDown == other.propagatesSkylightDown
            && lightBlock == other.lightBlock && largeCollisionShape == other.largeCollisionShape
            && isCollisionShapeFullBlock == other.isCollisionShapeFullBlock && micron$codes == other.micron$codes
            && collisionShape == other.collisionShape && occlusionShapes == other.occlusionShapes
            && faceSturdy == other.faceSturdy;
    }
}
