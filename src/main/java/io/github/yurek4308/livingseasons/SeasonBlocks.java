package io.github.yurek4308.livingseasons;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SeasonBlocks {
	/** Ice made by winter. A separate block, so ice placed by players never melts in spring. */
	public static final Block RIVER_ICE = register("river_ice",
			new RiverIceBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ICE)));

	private static final Map<Block, SnowyPlantBlock> SNOWY_PLANTS = new LinkedHashMap<>();

	static {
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

	private static <T extends Block> T register(String name, T block) {
		return Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), block);
	}

	static void init() {
		// Loading the class registers the blocks.
	}
}
