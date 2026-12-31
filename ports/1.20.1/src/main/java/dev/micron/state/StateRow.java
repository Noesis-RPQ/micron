package dev.micron.state;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Table;
import net.minecraft.world.level.block.state.properties.Property;

public interface StateRow {
    Table<Property<?>, Comparable<?>, ?> micron$neighbours();
    void micron$install(StateLayout layout, int key, ImmutableMap<Property<?>, Comparable<?>> keys);
}
