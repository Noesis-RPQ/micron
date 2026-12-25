package dev.micron.mixin;

import dev.micron.StateCachePool;
import dev.micron.geometry.IndexedFaces;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class FaceStateMixin implements IndexedFaces {
    @Shadow protected BlockBehaviour.BlockStateBase.Cache cache;

    @Inject(method = "initCache", at = @At("RETURN"), require = 0)
    private void micron$shareCache(CallbackInfo ci) {
        if (cache != null) cache = StateCachePool.intern(cache);
    }

    @Override public int micron$face(int side) {
        return ((Object)cache) instanceof IndexedFaces indexed ? indexed.micron$face(side) : 0;
    }
}
