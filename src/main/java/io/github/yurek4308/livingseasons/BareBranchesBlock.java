package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

/** What is left of a block of leaves in winter. It still belongs to its tree and turns green again in spring. */
public class BareBranchesBlock extends LeavesBlock {
	private final Block leaves;

	public BareBranchesBlock(Block leaves) {
		// Written out instead of copied: another mod's leaves may have settings that only fit their own block.
		super(Properties.of().mapColor(MapColor.WOOD).strength(0.2F).randomTicks().sound(SoundType.AZALEA_LEAVES)
				.noOcclusion().noCollission().ignitedByLava().pushReaction(PushReaction.DESTROY).noLootTable()
				.isValidSpawn((state, level, pos, type) -> false).isSuffocating((state, level, pos) -> false)
				.isViewBlocking((state, level, pos) -> false).isRedstoneConductor((state, level, pos) -> false));
		this.leaves = leaves;
	}

	public Block leaves() {
		return leaves;
	}

	@Override
	public MutableComponent getName() {
		return Component.translatable("block.livingseasons.bare_branches", leaves.getName());
	}

	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
		return params.getLevel().getRandom().nextInt(10) == 0 ? List.of(new ItemStack(Items.STICK)) : List.of();
	}

	@Override
	protected boolean skipRendering(BlockState state, BlockState neighbour, Direction side) {
		return neighbour.getBlock() instanceof BareBranchesBlock || super.skipRendering(state, neighbour, side);
	}

	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return new ItemStack(leaves);
	}
}
