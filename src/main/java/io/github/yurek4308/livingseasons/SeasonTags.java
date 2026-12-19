package io.github.yurek4308.livingseasons;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Block tags that data packs and other mods can fill in. */
public final class SeasonTags {
	/** Leaves that fall in autumn. */
	public static final TagKey<Block> DECIDUOUS = tag("deciduous_leaves");
	/** Leaves and needles that stay all year. */
	public static final TagKey<Block> EVERGREEN = tag("evergreen_leaves");
	public static final TagKey<Block> HEAT_STRONG = tag("heat/strong");
	public static final TagKey<Block> HEAT_MEDIUM = tag("heat/medium");
	public static final TagKey<Block> HEAT_WEAK = tag("heat/weak");
	public static final TagKey<Block> COLD = tag("cold");

	private SeasonTags() {
	}

	private static TagKey<Block> tag(String path) {
		return TagKey.create(Registries.BLOCK, LivingSeasons.id(path));
	}
}
