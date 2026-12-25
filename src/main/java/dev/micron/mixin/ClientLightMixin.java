package dev.micron.mixin;

import dev.micron.SharedLight;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ClientPacketListener.class)
abstract class ClientLightMixin {
    // A previous packet hook may retain the supplied array.
    @ModifyArg(method = "readSectionList", index = 2, require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;queueSectionData(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/DataLayer;)V"))
    private DataLayer micron$light(DataLayer data) {
        return SharedLight.snapshot(data, true);
    }
}
