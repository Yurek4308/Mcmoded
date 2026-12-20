package io.github.yurek4308.livingseasons;

import net.minecraft.world.item.Item;

/** What a swim ring looks like. */
public enum RingDesign {
	STRIPES("swim_ring"), WATERMELON("watermelon_swim_ring"), DOUGHNUT("doughnut_swim_ring"), ORANGE("orange_swim_ring"), STARFISH("starfish_swim_ring");

	/** Name of the item and of its picture. */
	public final String id;

	RingDesign(String id) {
		this.id = id;
	}

	public Item item() {
		return Leisure.SWIM_RINGS.get(ordinal());
	}

	static RingDesign at(int index) {
		return values()[Math.floorMod(index, values().length)];
	}

	static RingDesign byName(String id) {
		for (RingDesign design : values()) {
			if (design.id.equals(id)) {
				return design;
			}
		}
		return STRIPES;
	}
}
