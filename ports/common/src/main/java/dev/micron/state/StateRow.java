package dev.micron.state;

import net.minecraft.world.level.block.state.properties.Property;

public interface StateRow {
    Property<?>[] micron$keys();
    Comparable<?>[] micron$values();
    Object[][] micron$neighbors();
    void micron$install(StateLayout layout, int key);
}
