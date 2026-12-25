package dev.micron.mixin;

import dev.micron.StructureBlocks;
import java.util.List;
import java.util.function.Function;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(StructureTemplate.Palette.class)
abstract class StructurePaletteMixin {
    @Shadow @Final private List<StructureBlockInfo> blocks;

    @ModifyArg(method = "blocks(Lnet/minecraft/world/level/block/Block;)Ljava/util/List;",
        index = 1, require = 0, at = @At(value = "INVOKE",
        target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"))
    private Function<Block, List<StructureBlockInfo>> micron$filter(Function<Block, List<StructureBlockInfo>> vanilla) {
        return blocks instanceof StructureBlocks packed ? packed::matching : vanilla;
    }
}
