package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * Meltwater over the banks. It looks and feels like water, but never flows by itself and never
 * becomes a spring, so every drop of it is gone again by summer.
 *
 * <p>The level is its height in eighths of a block. It thins out towards the edge and has no step there.
 */
public class FloodWaterBlock extends LiquidBlock {
	public static final int REACH = 12;
	public static final int FULL = 8;
	public static final IntegerProperty DISTANCE = IntegerProperty.create("from_river", 0, REACH);

	public FloodWaterBlock(Properties properties) {
		super(Fluids.WATER, properties);
		registerDefaultState(stateDefinition.any().setValue(LEVEL, FULL).setValue(DISTANCE, 0));
	}

	/** How high the water stands, 1 to 8. */
	static int heightOf(BlockState state) {
		int level = state.getValue(LEVEL);
		int height = level == 0 || level > FULL ? FULL : level;
		return Math.max(1, Math.min(height, FULL - state.getValue(DISTANCE) * 7 / REACH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(DISTANCE);
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return Fluids.WATER.getFlowing(heightOf(state), false);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
			BlockPos pos, BlockPos neighbourPos) {
		return state;
	}

	@Override
	public ItemStack pickupBlock(Player player, LevelAccessor level, BlockPos pos, BlockState state) {
		return ItemStack.EMPTY;
	}
}
