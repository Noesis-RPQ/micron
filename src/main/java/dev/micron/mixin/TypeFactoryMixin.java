package dev.micron.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.types.Type;
import com.mojang.datafixers.types.templates.CompoundList.CompoundListType;
import com.mojang.datafixers.types.templates.List.ListType;
import com.mojang.datafixers.types.templates.Tag.TagType;
import dev.micron.TypeGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DSL.class, remap = false)
interface TypeFactoryMixin {
    @ModifyReturnValue(method = {
        "and(Lcom/mojang/datafixers/types/Type;Lcom/mojang/datafixers/types/Type;)Lcom/mojang/datafixers/types/Type;",
        "or(Lcom/mojang/datafixers/types/Type;Lcom/mojang/datafixers/types/Type;)Lcom/mojang/datafixers/types/Type;",
        "func(Lcom/mojang/datafixers/types/Type;Lcom/mojang/datafixers/types/Type;)Lcom/mojang/datafixers/types/Type;",
        "named(Ljava/lang/String;Lcom/mojang/datafixers/types/Type;)Lcom/mojang/datafixers/types/Type;"
    }, at = @At("RETURN"), require = 0)
    private static Type<?> micron$binary(Type<?> node) {
        return TypeGraph.share(node);
    }

    @ModifyReturnValue(method = "field(Ljava/lang/String;Lcom/mojang/datafixers/types/Type;)Lcom/mojang/datafixers/types/templates/Tag$TagType;",
        at = @At("RETURN"), require = 0)
    private static TagType<?> micron$tag(TagType<?> node) {
        return (TagType<?>)TypeGraph.share(node);
    }

    @ModifyReturnValue(method = "list(Lcom/mojang/datafixers/types/Type;)Lcom/mojang/datafixers/types/templates/List$ListType;",
        at = @At("RETURN"), require = 0)
    private static ListType<?> micron$list(ListType<?> node) {
        return (ListType<?>)TypeGraph.share(node);
    }

    @ModifyReturnValue(method = "compoundList(Lcom/mojang/datafixers/types/Type;Lcom/mojang/datafixers/types/Type;)Lcom/mojang/datafixers/types/templates/CompoundList$CompoundListType;",
        at = @At("RETURN"), require = 0)
    private static CompoundListType<?, ?> micron$compoundList(CompoundListType<?, ?> node) {
        return (CompoundListType<?, ?>)TypeGraph.share(node);
    }
}

