package io.github.yurek4308.livingseasons.client;

import com.google.common.collect.ImmutableList;
import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.block.model.Variant;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Models for blocks that exist once per tree or plant. They need no files, so they also work for other mods. */
final class SeasonModels {
	private static final int SHAPES = 3;
	/** Ground that takes footprints, besides every kind of snow layer. */
	private static final Set<Block> SOFT = Set.of(Blocks.SNOW_BLOCK, Blocks.SAND, Blocks.RED_SAND, Blocks.MUD);

	private SeasonModels() {
	}

	static List<SnowyPlantBlock> snowyBlocks() {
		List<SnowyPlantBlock> blocks = new ArrayList<>(SeasonBlocks.snowyPlants().values());
		blocks.add((SnowyPlantBlock) SeasonBlocks.LOW_SNOW);
		return blocks;
	}

	static void load(ModelLoadingPlugin.Context context) {
		branches(context);
		Map<ModelResourceLocation, SnowyPlantBlock> snowy = new HashMap<>();
		for (SnowyPlantBlock block : snowyBlocks()) {
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				snowy.put(BlockModelShaper.stateToModelLocation(state), block);
			}
			context.registerBlockStateResolver(block, resolver -> {
				MultiVariant[] snow = new MultiVariant[9];
				for (int layers = 1; layers <= 8; layers++) {
					ResourceLocation model = ResourceLocation.withDefaultNamespace(
							layers == 8 ? "block/snow_block" : "block/snow_height" + layers * 2);
					snow[layers] = new MultiVariant(ImmutableList.of(
							new Variant(model, BlockModelRotation.X0_Y0.getRotation(), false, 1)));
				}
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					resolver.setModel(state, snow[state.getValue(SnowLayerBlock.LAYERS)]);
				}
			});
		}
		Set<ModelResourceLocation> soft = new HashSet<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			// Tags are not known yet while models load.
			if (!(block instanceof SnowyPlantBlock) && (block instanceof SnowLayerBlock || SOFT.contains(block))) {
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					soft.add(BlockModelShaper.stateToModelLocation(state));
				}
			}
		}
		Map<ModelResourceLocation, Block> leaves = new HashMap<>();
		for (Block block : BareTrees.all().keySet()) {
			for (BlockState state : block.getStateDefinition().getPossibleStates()) {
				leaves.put(BlockModelShaper.stateToModelLocation(state), block);
			}
		}
		context.modifyModelAfterBake().register((model, baking) -> {
			ModelResourceLocation id = baking.topLevelId();
			if (model == null || id == null) {
				return model;
			}
			SnowyPlantBlock plant = snowy.get(id);
			if (plant != null) {
				return new DentedModel(new SnowyPlantModel(model, plant));
			}
			if (soft.contains(id)) {
				return new DentedModel(model);
			}
			Block tree = leaves.get(id);
			if (tree == null) {
				return model;
			}
			BakedModel leafy = PaintedLeavesModel.wrap(model, tree);
			return BushyLeavesModel.wrap(leafy, tree.defaultBlockState());
		});
	}

	private static void branches(ModelLoadingPlugin.Context context) {
		List<Variant> variants = new ArrayList<>();
		for (int shape = 0; shape < SHAPES; shape++) {
			for (int turn = 0; turn < 360; turn += 90) {
				variants.add(new Variant(LivingSeasons.id("block/branches_" + shape),
						BlockModelRotation.by(0, turn).getRotation(), false, 1));
			}
		}
		for (Block branches : BareTrees.all().values()) {
			context.registerBlockStateResolver(branches, resolver -> {
				MultiVariant model = new MultiVariant(ImmutableList.copyOf(variants));
				for (BlockState state : branches.getStateDefinition().getPossibleStates()) {
					resolver.setModel(state, model);
				}
			});
		}
	}
}
