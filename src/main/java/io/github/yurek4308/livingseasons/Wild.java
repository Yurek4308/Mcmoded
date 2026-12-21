package io.github.yurek4308.livingseasons;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/** Everything that comes up in the woods and meadows by itself, each kind in places and at a time of its own. */
public enum Wild {
	/** Near birches and oaks. */
	PORCINI("porcini", false, 1.65F, 2.65F, Place.NEAR_TREES, BlockTags.LOGS),
	CHANTERELLE("chanterelle", false, 1.2F, 2.5F, Place.NEAR_TREES, BlockTags.LOGS),
	BIRCH_BOLETE("birch_bolete", false, 1.3F, 2.65F, Place.NEAR_TREES, BlockTags.BIRCH_LOGS),
	RUSSULA("russula", false, 1.15F, 2.6F, Place.NEAR_TREES, BlockTags.LOGS),
	/** Poisonous. It looks like a russula, but wears a skirt on the stem and stands in a cup. */
	DEATH_CAP("death_cap", false, 1.6F, 2.65F, Place.NEAR_TREES, BlockTags.LOGS),
	WILD_STRAWBERRY("wild_strawberry", true, 0.95F, 1.45F, Place.SUNNY, null),
	BLUEBERRY("blueberry", true, 1.3F, 1.95F, Place.NEAR_TREES, BlockTags.LOGS),
	RASPBERRY("raspberry", true, 1.35F, 1.9F, Place.SUNNY, BlockTags.LOGS),
	BLACKBERRY("blackberry", true, 1.7F, 2.35F, Place.NEAR_TREES, BlockTags.LOGS);

	enum Place {
		/** A few steps from a trunk. */
		NEAR_TREES(4),
		/** Nothing but sky above. If it needs trees at all, then at the edge of the wood. */
		SUNNY(8);

		final int reach;

		Place(int reach) {
			this.reach = reach;
		}
	}

	/** Plants come up before they bear, and stand a little longer. */
	private static final float BEFORE = 0.2F;
	private static final float AFTER = 0.15F;

	public final String id;
	public final boolean berries;
	/** When it can be picked, as a part of the year. */
	public final float begins;
	public final float ends;
	final Place place;
	@Nullable
	final TagKey<Block> trees;
	/** Where it grows. Data packs can add the woods of other mods. */
	public final TagKey<Biome> biomes;

	Wild(String id, boolean berries, float begins, float ends, Place place, @Nullable TagKey<Block> trees) {
		this.id = id;
		this.berries = berries;
		this.begins = begins;
		this.ends = ends;
		this.place = place;
		this.trees = trees;
		this.biomes = TagKey.create(Registries.BIOME, LivingSeasons.id("grows_wild/" + id));
	}

	public boolean bears(float year) {
		return year >= begins && year < ends;
	}

	/** Whether it stands in the woods at this time of the year, with or without berries. */
	public boolean isAbout(float year) {
		return berries ? year >= begins - BEFORE && year < ends + AFTER : bears(year);
	}
}
