package io.github.yurek4308.livingseasons;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Tags that data packs and other mods can fill in. */
public final class SeasonTags {
	/** Leaves that fall in autumn. */
	public static final TagKey<Block> DECIDUOUS = tag("deciduous_leaves");
	/** Leaves and needles that stay all year. */
	public static final TagKey<Block> EVERGREEN = tag("evergreen_leaves");
	public static final TagKey<Block> HEAT_STRONG = tag("heat/strong");
	public static final TagKey<Block> HEAT_MEDIUM = tag("heat/medium");
	public static final TagKey<Block> HEAT_WEAK = tag("heat/weak");
	public static final TagKey<Block> COLD = tag("cold");
	/** Blocks that collect drops, dust and frost like glass, although the mod does not recognise them. */
	public static final TagKey<Block> WINDOWS = tag("windows");
	public static final TagKey<Block> NOT_WINDOWS = tag("not_windows");

	/** Armour of other mods that keeps its wearer warm. */
	public static final TagKey<Item> WARM_ARMOR = TagKey.create(Registries.ITEM, LivingSeasons.id("warm_armor"));

	/** What quenches thirst: whole drinks, soups and the like, and fruit. */
	public static final TagKey<Item> DRINKS = TagKey.create(Registries.ITEM, LivingSeasons.id("drinks"));
	public static final TagKey<Item> JUICY = TagKey.create(Registries.ITEM, LivingSeasons.id("juicy"));
	public static final TagKey<Item> FRUITS = TagKey.create(Registries.ITEM, LivingSeasons.id("fruits"));

	private SeasonTags() {
	}

	private static TagKey<Block> tag(String path) {
		return TagKey.create(Registries.BLOCK, LivingSeasons.id(path));
	}
}
