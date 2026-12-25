package dev.micron.state;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.Map;
import net.minecraft.world.level.block.state.properties.Property;

public interface StateRow {
    Map<Property<?>, ?> micron$neighbours();
    void micron$install(StateLayout layout, int key, Reference2ObjectArrayMap<Property<?>, Comparable<?>> keys);
}
