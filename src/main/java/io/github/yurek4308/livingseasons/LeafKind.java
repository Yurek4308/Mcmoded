package io.github.yurek4308.livingseasons;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The colour a tree's leaves have when they fall. */
public enum LeafKind implements StringRepresentable {
	ORANGE, YELLOW, RED, BROWN;

	private static final Map<Block, LeafKind> KINDS = new ConcurrentHashMap<>();

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static LeafKind of(Block leaves) {
		return KINDS.computeIfAbsent(leaves, LeafKind::decide);
	}

	private static LeafKind decide(Block leaves) {
		String name = BuiltInRegistries.BLOCK.getKey(leaves).getPath();
		if (name.startsWith("dark_oak") || name.contains("walnut") || name.contains("brown") || name.contains("dead")) {
			return BROWN;
		}
		if (name.contains("cherry") || name.contains("maple") || name.contains("red") || name.contains("plum")
				|| name.contains("rowan")) {
			return RED;
		}
		if (name.contains("birch") || name.contains("aspen") || name.contains("poplar") || name.contains("acacia")
				|| name.contains("willow") || name.contains("yellow") || name.contains("gold") || name.contains("ginkgo")
				|| name.contains("larch")) {
			return YELLOW;
		}
		if (name.startsWith("oak") || name.contains("orange")) {
			return ORANGE;
		}
		// A tree nobody has heard of still gets the same colour every year.
		return values()[Math.floorMod(name.hashCode(), values().length)];
	}
}
