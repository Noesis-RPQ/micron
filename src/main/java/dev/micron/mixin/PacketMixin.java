package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.micron.TileStorage;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PalettedContainer.Data.class)
abstract class PacketMixin {
    @WrapOperation(method = "getSerializedSize", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/BitStorage;getRaw()[J"), require = 0)
    private long[] micron$size(BitStorage storage, Operation<long[]> vanilla) {
        return storage instanceof TileStorage tile ? tile.packetWords(true) : vanilla.call(storage);
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/util/BitStorage;getRaw()[J"), require = 0)
    private long[] micron$write(BitStorage storage, Operation<long[]> vanilla) {
        return storage instanceof TileStorage tile ? tile.packetWords(false) : vanilla.call(storage);
    }
}
