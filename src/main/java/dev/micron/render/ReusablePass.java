package dev.micron.render;

import com.mojang.blaze3d.opengl.GlRenderPass;
import java.lang.reflect.Modifier;
import java.util.Arrays;

public interface ReusablePass {
    // Only reuse GlRenderPass when no third-party mixin added extra instance state.
    boolean REUSABLE = Arrays.stream(GlRenderPass.class.getDeclaredFields())
        .filter(f -> !Modifier.isStatic(f.getModifiers()))
        .count() == 12;

    void micron$reset();
    void micron$releaseRefs();
}
