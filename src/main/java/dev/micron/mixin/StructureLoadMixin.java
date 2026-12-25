package dev.micron.mixin;

import dev.micron.StructureBlocks;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(StructureTemplate.class)
abstract class StructureLoadMixin {
    // Only the private, newly sorted list built during NBT load. Never replace a caller's list.
    @ModifyArg(method = "loadPalette", index = 0, require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate$Palette;<init>(Ljava/util/List;)V"))
    private List<StructureBlockInfo> micron$load(List<StructureBlockInfo> source) {
        return StructureBlocks.compact(source);
    }
}
