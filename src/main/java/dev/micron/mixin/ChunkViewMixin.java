package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkAccess.class)
abstract class ChunkViewMixin {
    @Unique private volatile PalettedContainerFactory micron$pending;

    @Shadow private static void replaceMissingSections(PalettedContainerFactory factory, LevelChunkSection[] sections) {
        throw new AssertionError();
    }

    // GetSections, getSection and getNoiseBiome on this exact view read the wrapped chunk.
    @WrapWithCondition(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/chunk/ChunkAccess;replaceMissingSections(Lnet/minecraft/world/level/chunk/PalettedContainerFactory;[Lnet/minecraft/world/level/chunk/LevelChunkSection;)V"),
        require = 0)
    private boolean micron$defer(PalettedContainerFactory factory, LevelChunkSection[] sections) {
        if (((Object)this).getClass() != ImposterProtoChunk.class || factory == null) return true;
        micron$pending = factory;
        return false;
    }

    // A direct base-class read still receives independent, fully initialized sections.
    @ModifyExpressionValue(method = "*", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
        target = "Lnet/minecraft/world/level/chunk/ChunkAccess;sections:[Lnet/minecraft/world/level/chunk/LevelChunkSection;"), require = 0)
    private LevelChunkSection[] micron$resolve(LevelChunkSection[] sections) {
        if (micron$pending != null) micron$initialize(sections);
        return sections;
    }

    @Unique private synchronized void micron$initialize(LevelChunkSection[] sections) {
        var factory = micron$pending;
        if (factory == null) return;
        replaceMissingSections(factory, sections);
        micron$pending = null;
    }
}
