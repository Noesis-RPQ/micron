package dev.micron.mixin;

import dev.micron.Compatibility;
import dev.micron.TileStorage;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PalettedContainer.class, priority = 850)
abstract class PalettedContainerMixin<T> {
    @Shadow private volatile PalettedContainer.Data<T> data;

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/Strategy;Lnet/minecraft/world/level/chunk/Configuration;"
        + "Lnet/minecraft/util/BitStorage;Lnet/minecraft/world/level/chunk/Palette;)V", at = @At("RETURN"), require = 0)
    private void micron$disk(CallbackInfo ci) {
        micron$compact();
    }

    @Inject(method = "read", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/chunk/PalettedContainer;release()V", ordinal = 0), require = 0)
    private void micron$network(CallbackInfo ci) {
        micron$compact();
    }

    @Unique private void micron$compact() {
        if (!Compatibility.ENABLED) return;
        var current = data;
        BitStorage compact = TileStorage.compact(current.storage());
        if (current.storage() != compact) {
            data = new PalettedContainer.Data<>(current.configuration(), compact, current.palette());
        }
    }
}
