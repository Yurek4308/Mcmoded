package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Water that froze as it fell or ran: a column of ice where it fell, a thin sheet where it ran over the ground. In the thaw it melts
 * away again, and the water above starts running.
 */
public class FrozenFallBlock extends Block {
	public static final MapCodec<FrozenFallBlock> CODEC = simpleCodec(FrozenFallBlock::new);
	/** Where the water fell: a full column. Otherwise a sheet on the ground. */
	public static final BooleanProperty FALLING = BooleanProperty.create("falling");
	private static final VoxelShape SHEET = Block.box(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);

	public FrozenFallBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FALLING, true));
	}

	@Override
	protected MapCodec<FrozenFallBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FALLING);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FALLING) ? super.getShape(state, level, pos, context) : SHEET;
	}

	@Override
	protected boolean skipRendering(BlockState state, BlockState neighbour, Direction side) {
		return neighbour.is(this) && state.getValue(FALLING) && neighbour.getValue(FALLING) || super.skipRendering(state, neighbour, side);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (Climate.outdoorTemperature(level, pos) > 1.0F || Climate.warmth(level, pos) >= Climate.MELTING) {
			// The water above takes over again where the ice was.
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			if (random.nextInt(4) == 0) {
				level.playSound(null, pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.8F, 0.9F + random.nextFloat() * 0.2F);
			}
		}
	}
}
