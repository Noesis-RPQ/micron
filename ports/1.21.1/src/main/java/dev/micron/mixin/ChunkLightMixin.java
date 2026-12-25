package dev.micron.mixin;

import dev.micron.SharedLight;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChunkSerializer.class)
abstract class ChunkLightMixin {
    @ModifyArg(method = "read", index = 2, require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;queueSectionData(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/DataLayer;)V"))
    private static DataLayer micron$light(DataLayer data) {
        return SharedLight.snapshot(data, true);
    }
}
