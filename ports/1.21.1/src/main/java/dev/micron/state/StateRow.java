package dev.micron.state;

import com.google.common.collect.Table;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.properties.Property;

public interface StateRow {
    Table<Property<?>, Comparable<?>, ?> micron$neighbours();
    void micron$install(StateLayout layout, int key, Reference2ObjectArrayMap<Property<?>, Comparable<?>> keys);
}
