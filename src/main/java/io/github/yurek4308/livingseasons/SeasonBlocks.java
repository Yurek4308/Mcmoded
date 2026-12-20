package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.fabricmc.fabric.api.registry.CompostingChanceRegistry;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class SeasonBlocks {
	/** Ice made by winter. A separate block, so ice placed by players never melts in spring. */
	public static final Block RIVER_ICE = register("river_ice",
			new RiverIceBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ICE)));

	/** Snow lying on stairs and slabs. */
	public static final Block ROOF_SNOW = register("roof_snow", new RoofSnowBlock(
			BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).replaceable().strength(0.1F).sound(SoundType.SNOW)
					.forceSolidOff().noOcclusion().pushReaction(PushReaction.DESTROY)));
	/** Snow on fields and paths. */
	public static final Block LOW_SNOW = register("low_snow",
			SnowyPlantBlock.around(Blocks.AIR, List.of(Blocks.AIR.defaultBlockState())));
	public static final Block MUD_PUDDLE = register("mud_puddle", new MudPuddleBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.TERRACOTTA_BROWN).strength(0.1F).sound(SoundType.MUD).replaceable().noCollission().noOcclusion()
			.speedFactor(0.7F).pushReaction(PushReaction.DESTROY).noLootTable()));
	public static final Block LEAF_PILE = register("leaf_pile", new LeafPileBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_ORANGE).strength(0.1F).sound(SoundType.AZALEA_LEAVES)
			.noOcclusion().forceSolidOff().ignitedByLava().pushReaction(PushReaction.DESTROY)));
	public static final Item LEAF_PILE_ITEM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("leaf_pile"),
			new BlockItem(LEAF_PILE, new Item.Properties()));
	public static final Block HAILSTONES = register("hailstones", new HailstonesBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.ICE).strength(0.05F).sound(SoundType.GRAVEL).replaceable().noCollission().noOcclusion()
			.pushReaction(PushReaction.DESTROY)));
	/** Meltwater over the river banks. */
	public static final Block FLOOD_WATER = register("flood_water",
			new FloodWaterBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)));
	public static final Block GRASS_FIRE = register("grass_fire",
			new GrassFireBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FIRE).noLootTable()));
	/** What a grass fire leaves behind. Saplings grow fast on it. */
	public static final Block SCORCHED_EARTH = register("scorched_earth",
			new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.DIRT).mapColor(MapColor.COLOR_BLACK)));

	public static final Block SNOWDROP = register("snowdrop", new SnowdropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT)
			.noCollission().instabreak().randomTicks().sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY)));
	public static final Item SNOWDROP_ITEM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("snowdrop"),
			new BlockItem(SNOWDROP, new Item.Properties()));

	/** Icicles under eaves. They can be hung up again, or eaten. */
	public static final Block ICICLE = register("icicle", new IcicleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.ICE)
			.strength(0.2F).sound(SoundType.GLASS).noOcclusion().noCollission().forceSolidOff().friction(0.98F).pushReaction(PushReaction.DESTROY)));
	public static final Item ICICLE_ITEM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("icicle"), new BlockItem(ICICLE,
			new Item.Properties().food(new FoodProperties.Builder().nutrition(0).saturationModifier(0.0F).alwaysEdible().build())));
	/** One jar for each colour of light, in the order of {@link Firefly.Glow}. */
	public static final List<FireflyJarBlock> FIREFLY_JARS = Arrays.stream(Firefly.Glow.values()).map(SeasonBlocks::jar).toList();

	/** Poplar fluff in early summer. */
	public static final SimpleParticleType FLUFF_PARTICLE = particle("fluff");
	/** Gossamer on still days in early autumn. */
	public static final SimpleParticleType GOSSAMER_PARTICLE = particle("gossamer");
	public static final SimpleParticleType PETAL_PARTICLE = particle("petal");
	/** Warm breath in cold air, and steam above anything hot. */
	public static final SimpleParticleType BREATH_PARTICLE = particle("breath");
	public static final SimpleParticleType SAND_PARTICLE = particle("sand");
	public static final SimpleParticleType FIREFLY_PARTICLE = particle("firefly");
	/** One that cannot leave its jar. */
	public static final SimpleParticleType JAR_FIREFLY_PARTICLE = particle("jar_firefly");
	public static final SimpleParticleType BUTTERFLY_PARTICLE = particle("butterfly");
	public static final SimpleParticleType MOTH_PARTICLE = particle("moth");

	/** A tumbling autumn leaf. */
	public static final SimpleParticleType LEAF_PARTICLE = Registry.register(BuiltInRegistries.PARTICLE_TYPE,
			LivingSeasons.id("autumn_leaf"), FabricParticleTypes.simple());

	/** A hailstone. */
	public static final SimpleParticleType HAIL_PARTICLE = Registry.register(BuiltInRegistries.PARTICLE_TYPE,
			LivingSeasons.id("hailstone"), FabricParticleTypes.simple());

	private SeasonBlocks() {
	}

	/** Plants that can stand in snow, each with its snow-covered version. */
	public static Map<Block, SnowyPlantBlock> snowyPlants() {
		return SnowyPlants.all();
	}

	private static FireflyJarBlock jar(Firefly.Glow glow) {
		FireflyJarBlock jar = register(glow.id + "_jar", new FireflyJarBlock(glow, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW)
				.strength(0.3F).sound(SoundType.GLASS).lightLevel(state -> 10).noOcclusion().pushReaction(PushReaction.DESTROY)));
		Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(glow.id + "_jar"), new BlockItem(jar, new Item.Properties()));
		return jar;
	}

	private static SimpleParticleType particle(String name) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id(name), FabricParticleTypes.simple());
	}

	private static <T extends Block> T register(String name, T block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	static void init() {
		BareTrees.init();
		SnowyPlants.init();
		FlammableBlockRegistry.getDefaultInstance().add(LEAF_PILE, 60, 100);
		CompostingChanceRegistry.INSTANCE.add(LEAF_PILE_ITEM, 0.3F);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS)
				.register(entries -> {
					entries.addAfter(Items.SNOW, ICICLE_ITEM, LEAF_PILE_ITEM);
					entries.addAfter(Items.LILY_OF_THE_VALLEY, SNOWDROP_ITEM);
				});
		CompostingChanceRegistry.INSTANCE.add(SNOWDROP_ITEM, 0.65F);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> entries.addAfter(Items.SOUL_LANTERN, FIREFLY_JARS.toArray(FireflyJarBlock[]::new)));
	}
}
