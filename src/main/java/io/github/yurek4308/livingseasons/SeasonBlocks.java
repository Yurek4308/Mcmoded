package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.fabricmc.fabric.api.registry.CompostingChanceRegistry;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SeasonBlocks {
	/** Ice made by winter. A separate block, so ice placed by players never melts in spring. */
	public static final Block RIVER_ICE = register("river_ice",
			new RiverIceBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ICE)));

	/** Snow lying on stairs. */
	public static final Block ROOF_SNOW = register("roof_snow", new RoofSnowBlock(
			BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).replaceable().strength(0.1F).sound(SoundType.SNOW)
					.noCollission().noOcclusion().pushReaction(PushReaction.DESTROY)));
	public static final Block LEAF_PILE = register("leaf_pile", new LeafPileBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_ORANGE).strength(0.1F).sound(SoundType.AZALEA_LEAVES)
			.noOcclusion().forceSolidOff().ignitedByLava().pushReaction(PushReaction.DESTROY)));
	public static final Item LEAF_PILE_ITEM = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("leaf_pile"),
			new BlockItem(LEAF_PILE, new Item.Properties()));
	/** Meltwater over the river banks. */
	public static final Block FLOOD_WATER = register("flood_water",
			new FloodWaterBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)));
	public static final Block GRASS_FIRE = register("grass_fire",
			new GrassFireBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FIRE).noLootTable()));
	/** What a grass fire leaves behind. Saplings grow fast on it. */
	public static final Block SCORCHED_EARTH = register("scorched_earth",
			new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.DIRT).mapColor(MapColor.COLOR_BLACK)));

	/** A tumbling autumn leaf. */
	public static final SimpleParticleType LEAF_PARTICLE = Registry.register(BuiltInRegistries.PARTICLE_TYPE,
			LivingSeasons.id("autumn_leaf"), FabricParticleTypes.simple());

	private static final Map<Block, BareBranchesBlock> BARE_BRANCHES = new LinkedHashMap<>();
	private static final Map<Block, SnowyPlantBlock> SNOWY_PLANTS = new LinkedHashMap<>();

	static {
		for (Block leaves : new Block[] {Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.BIRCH_LEAVES}) {
			String name = BuiltInRegistries.BLOCK.getKey(leaves).getPath().replace("_leaves", "_branches");
			BARE_BRANCHES.put(leaves, register("bare_" + name,
					new BareBranchesBlock(leaves, BlockBehaviour.Properties.ofFullCopy(leaves).noCollission())));
		}
		Block[] plants = {
				Blocks.SHORT_GRASS, Blocks.FERN, Blocks.DANDELION, Blocks.POPPY, Blocks.BLUE_ORCHID,
				Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.RED_TULIP, Blocks.ORANGE_TULIP, Blocks.WHITE_TULIP,
				Blocks.PINK_TULIP, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.LILY_OF_THE_VALLEY
		};
		for (Block plant : plants) {
			String name = "snowy_" + BuiltInRegistries.BLOCK.getKey(plant).getPath();
			SNOWY_PLANTS.put(plant, register(name,
					new SnowyPlantBlock(plant, BlockBehaviour.Properties.ofFullCopy(Blocks.SNOW))));
		}
	}

	private SeasonBlocks() {
	}

	/** Plants that can stand in snow, each with its snow-covered version. */
	public static Map<Block, SnowyPlantBlock> snowyPlants() {
		return Collections.unmodifiableMap(SNOWY_PLANTS);
	}

	/** Leaves that fall in autumn, each with the branches it leaves behind. */
	public static Map<Block, BareBranchesBlock> bareBranches() {
		return Collections.unmodifiableMap(BARE_BRANCHES);
	}

	private static <T extends Block> T register(String name, T block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	static void init() {
		// Loading the class registers the blocks.
		FlammableBlockRegistry.getDefaultInstance().add(LEAF_PILE, 60, 100);
		CompostingChanceRegistry.INSTANCE.add(LEAF_PILE_ITEM, 0.3F);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS)
				.register(entries -> entries.addAfter(Items.SNOW, LEAF_PILE_ITEM));
	}
}
