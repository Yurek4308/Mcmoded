package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.registry.RegistryEntryAddedCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.AzaleaBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Gives every small plant, from the game or from another mod, a version that stands in snow. */
public final class SnowyPlants {
	/** Plants with more looks than this are left alone, to keep the number of block states sane. */
	private static final int MOST_FORMS = 16;
	private static final Map<Block, SnowyPlantBlock> SNOWY = new LinkedHashMap<>();

	private SnowyPlants() {
	}

	static void init() {
		for (Block block : new ArrayList<>(BuiltInRegistries.BLOCK.stream().toList())) {
			consider(BuiltInRegistries.BLOCK.getKey(block), block);
		}
		RegistryEntryAddedCallback.event(BuiltInRegistries.BLOCK).register((rawId, id, block) -> consider(id, block));
	}

	private static void consider(ResourceLocation id, Block block) {
		if (!(block instanceof BushBlock) || SNOWY.containsKey(block)
				// Water plants, floating leaves and bushes that carry snow on top like a block.
				|| block instanceof LiquidBlockContainer || block instanceof WaterlilyBlock || block instanceof AzaleaBlock
				|| block instanceof PitcherCropBlock) {
			return;
		}
		List<BlockState> forms = new ArrayList<>();
		for (BlockState state : block.getStateDefinition().getPossibleStates()) {
			if (!state.hasProperty(DoublePlantBlock.HALF) || state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER) {
				forms.add(state);
			}
		}
		if (forms.size() > MOST_FORMS) {
			return;
		}
		String name = id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)
				? "snowy_" + id.getPath() : "snowy/" + id.getNamespace() + "/" + id.getPath();
		SnowyPlantBlock snowy = SnowyPlantBlock.around(block, forms);
		SNOWY.put(block, snowy);
		Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id(name), snowy);
	}

	/** Plants that can stand in snow, each with its snow-covered version. */
	public static Map<Block, SnowyPlantBlock> all() {
		return Collections.unmodifiableMap(SNOWY);
	}

	static SnowyPlantBlock of(Block plant) {
		return SNOWY.get(plant);
	}
}
