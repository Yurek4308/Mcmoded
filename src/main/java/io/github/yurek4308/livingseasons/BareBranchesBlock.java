package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What is left of a block of leaves in winter. It still belongs to its tree and turns green again in spring. */
public class BareBranchesBlock extends LeavesBlock {
	private final Block leaves;

	public BareBranchesBlock(Block leaves, Properties properties) {
		super(properties);
		this.leaves = leaves;
	}

	public Block leaves() {
		return leaves;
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
