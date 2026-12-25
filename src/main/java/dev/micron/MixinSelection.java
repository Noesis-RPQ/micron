package dev.micron;

import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class MixinSelection implements IMixinConfigPlugin {
    private static final boolean FERRITECORE = FabricLoader.getInstance().isModLoaded("ferritecore");
    private static boolean loggedFerrite;

    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (!Compatibility.ENABLED) return false;
        if (FERRITECORE && (mixin.endsWith(".StateHolderMixin") || mixin.endsWith(".StateDefinitionMixin") || mixin.endsWith(".SupportCacheMixin") || mixin.endsWith(".FaceBakeryMixin") || mixin.endsWith(".QuadCacheMixin"))) {
            if (!loggedFerrite) {
                loggedFerrite = true;
                System.getLogger("Micron").log(System.Logger.Level.INFO,
                    "FerriteCore detected; deferring overlapping state/quad hooks (remove FerriteCore for full Micron optimizations)");
            }
            return false;
        }
        if (mixin.endsWith(".FoldCacheMixin")) {
            return !Compatibility.disabled("TypeGraph") && !Compatibility.disabled("FoldCache");
        }
        if (mixin.endsWith(".StructureLoadMixin") || mixin.endsWith(".StructurePaletteMixin")) {
            return !Compatibility.disabled("Structures");
        }
        if (mixin.endsWith(".TypeFactoryMixin") || mixin.endsWith(".TypeRewriteMixin")
                || mixin.endsWith(".DataFixersMixin") || mixin.endsWith(".UpgradeMixin")) {
            return !Compatibility.disabled("TypeGraph");
        }
        if (mixin.endsWith(".GlRenderPassMixin") || mixin.endsWith(".GlCommandEncoderMixin")
                || mixin.endsWith(".BidiMixin")) {
            return !Compatibility.disabled("RenderAlloc");
        }
        if (mixin.endsWith(".UnihexMixin")) return !Compatibility.disabled("Unihex");
        if (mixin.endsWith(".ChunkViewMixin")) return !Compatibility.disabled("ChunkViews");
        if (mixin.endsWith(".NativeCapacityMixin")) return !Compatibility.disabled("NativeCapacity");
        if (mixin.endsWith(".ChunkBatchMixin")) return !Compatibility.disabled("Batch");
        if (mixin.endsWith(".ClientLightMixin") || mixin.endsWith(".ChunkLightMixin")) {
            return !Compatibility.disabled("Sharing");
        }
        if (mixin.endsWith(".PalettedContainerMixin") || mixin.endsWith(".PacketMixin")) return true;
        if (mixin.endsWith(".FaceStateMixin") || mixin.endsWith(".FaceVisibilityMixin")
                || mixin.endsWith(".FaceBakeryMixin") || mixin.endsWith(".QuadCacheMixin")) {
            return !Compatibility.disabled("Geometry");
        }
        return !Compatibility.disabled("States");
    }

    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> local, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        if (!mixin.endsWith(".StateHolderMixin")) return;
        int reads = 0, writes = 0, exports = 0;
        for (var method : node.methods) {
            for (var instruction : method.instructions) {
                if (!(instruction instanceof MethodInsnNode call) || !node.name.equals(call.owner)) continue;
                if (call.name.endsWith("micron$read")) reads++;
                if (call.name.endsWith("micron$change")) writes++;
                if (call.name.endsWith("micron$expose")) exports++;
            }
        }
        // A partial set of hooks must never replace the original transition maps.
        if (reads == 4 && writes == 1 && exports == 1) return;
        for (var method : node.methods) {
            if (!method.name.equals("micron$neighbours")) continue;
            method.instructions.clear();
            method.localVariables = null;
            method.tryCatchBlocks.clear();
            method.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
            method.instructions.add(new InsnNode(Opcodes.ARETURN));
        }
        System.getLogger("Micron").log(System.Logger.Level.INFO,
            "Existing state transitions retained (hooks: " + reads + "/" + writes + "/" + exports + ")");
    }
}
