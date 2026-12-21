package io.github.yurek4308.livingseasons;

import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** A plant that comes up by itself. What a player has planted stays for good. */
public interface GrowsWild {
	BooleanProperty WILD = BooleanProperty.create("wild");

	Wild kind();
}
