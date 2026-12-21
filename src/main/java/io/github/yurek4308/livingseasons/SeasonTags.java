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

	/** Trunks that a tap for sap can hang on. */
	public static final TagKey<Block> SAP_LOGS = tag("sap_logs");

	/** Where mushrooms and berries come up by themselves, and what tells that people live near. */
	public static final TagKey<Block> FORAGE_GROUND = tag("forage_ground");
	public static final TagKey<Block> SETTLED = tag("settled");

	/** What May honey and heather honey are made from. */
	public static final TagKey<Block> BLOSSOMS = tag("honey/blossoms");
	public static final TagKey<Block> HEATH = tag("honey/heath");

	/** Armour of other mods that keeps its wearer warm. */
	public static final TagKey<Item> WARM_ARMOR = TagKey.create(Registries.ITEM, LivingSeasons.id("warm_armor"));

	/** What quenches thirst: whole drinks, soups and the like, and fruit. */
	public static final TagKey<Item> DRINKS = TagKey.create(Registries.ITEM, LivingSeasons.id("drinks"));
	public static final TagKey<Item> JUICY = TagKey.create(Registries.ITEM, LivingSeasons.id("juicy"));
	public static final TagKey<Item> FRUITS = TagKey.create(Registries.ITEM, LivingSeasons.id("fruits"));

	/** Fire that gives off cold instead of warmth. */
	public static final TagKey<Block> COLD_FIRE = TagKey.create(Registries.BLOCK, LivingSeasons.id("cold_fire"));
	/** What cools from the inside, such as an icicle. */
	public static final TagKey<Item> COLD_FOOD = TagKey.create(Registries.ITEM, LivingSeasons.id("cold_food"));
	/** Armour that does not get hotter inside. */
	public static final TagKey<Item> HEATPROOF_ARMOR = TagKey.create(Registries.ITEM, LivingSeasons.id("heatproof_armor"));

	/** Wild ground of the Nether on which ash stays lying. */
	public static final TagKey<Block> ASH_SETTLES = tag("ash_settles");

	/** Wild ground of the End on which the shards of stars stay lying. */
	public static final TagKey<Block> STARS_REST = tag("stars_rest");

	/** What a hammock can be tied to, besides anything with a firm side. */
	public static final TagKey<Block> HAMMOCK_POSTS = tag("hammock_posts");

	private SeasonTags() {
	}

	private static TagKey<Block> tag(String path) {
		return TagKey.create(Registries.BLOCK, LivingSeasons.id(path));
	}
}
