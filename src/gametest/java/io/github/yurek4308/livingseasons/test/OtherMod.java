package io.github.yurek4308.livingseasons.test;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Stands in for a mod with its own trees and snow that knows nothing about the seasons. */
public final class OtherMod implements ModInitializer {
	static final Block MAPLE_LEAVES = new LeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES));
	static final Block PINE_LEAVES = new LeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_LEAVES));
	static final Block ASH_SNOW = new SnowLayerBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SNOW)) { };

	@Override
	public void onInitialize() {
		register("maple_leaves", MAPLE_LEAVES);
		register("pine_leaves", PINE_LEAVES);
		register("ash_snow", ASH_SNOW);
	}

	private static void register(String name, Block block) {
		Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("othermod", name), block);
	}
}
