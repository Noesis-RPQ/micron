package dev.micron.mixin;

import com.google.common.collect.ImmutableList;
import dev.micron.state.StateLayout;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.StateHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StateDefinition.class)
abstract class StateDefinitionMixin {
    @Shadow @Final private ImmutableList<? extends StateHolder<?, ?>> states;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void micron$compact(CallbackInfo ci) {
        StateLayout.compact(states);
    }
}
