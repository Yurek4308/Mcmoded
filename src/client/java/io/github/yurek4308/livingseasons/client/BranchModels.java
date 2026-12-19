package io.github.yurek4308.livingseasons.client;

import com.google.common.collect.ImmutableList;
import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.block.model.Variant;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** One set of branch models serves every tree, also trees from other mods that have no files here. */
final class BranchModels {
	private static final int SHAPES = 3;

	private BranchModels() {
	}

	static void load(ModelLoadingPlugin.Context context) {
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
