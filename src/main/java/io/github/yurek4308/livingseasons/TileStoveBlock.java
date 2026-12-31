package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * A tiled stove. It is fired with wood like a fireplace, warms a little less while it burns, but its tiles take the heat in and
 * give it back for hours after the fire has gone out: a stove fired in the evening keeps the room warm through the night.
 */
public class TileStoveBlock extends FireplaceBlock {
	public static final MapCodec<TileStoveBlock> CODEC = simpleCodec(TileStoveBlock::new);
	public static final int MOST_WARMTH = 15;
	/** How much heat the tiles hold, from cold to as warm as they get. */
	public static final IntegerProperty WARMTH = IntegerProperty.create("warmth", 0, MOST_WARMTH);
	/** While the fire burns. A fireplace gives 18, a campfire 14. */
	public static final float BURNING = 16.0F;
	/** The tiles take in a share of heat this often while it burns, and give one back this often after. */
	public static final int TAKES_IN = 1600;
	public static final int GIVES_BACK = 1800;

	public TileStoveBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(WARMTH, 0));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(WARMTH);
	}

	/** How much it warms: like a fire while it burns, and after that what the tiles still hold. */
	public static float heatOf(BlockState state) {
		if (state.getValue(LIT)) {
			return BURNING;
		}
		int warmth = state.getValue(WARMTH);
		return warmth == 0 ? 0.0F : 6.0F + warmth * 0.62F;
	}

	/** A share of the wood burns away and the tiles take in a share of heat; when the fire is out they give it back slowly. */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		int warmth = state.getValue(WARMTH);
		if (state.getValue(LIT)) {
			int fuel = state.getValue(FUEL) - 1;
			BlockState next = state.setValue(WARMTH, Math.min(MOST_WARMTH, warmth + 2));
			if (fuel <= 0) {
				level.setBlockAndUpdate(pos, next.setValue(FUEL, 0).setValue(LIT, false));
				level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3F, 0.8F);
				level.scheduleTick(pos, this, GIVES_BACK);
				return;
			}
			level.setBlockAndUpdate(pos, next.setValue(FUEL, fuel));
			level.scheduleTick(pos, this, BURN);
		} else if (warmth > 0) {
			level.setBlockAndUpdate(pos, state.setValue(WARMTH, warmth - 1));
			if (warmth > 1) {
				level.scheduleTick(pos, this, GIVES_BACK);
			}
		}
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
		if (!level.isClientSide && (state.getValue(LIT) || state.getValue(WARMTH) > 0) && !level.getBlockTicks().hasScheduledTick(pos, this)) {
			level.scheduleTick(pos, this, state.getValue(LIT) ? BURN : GIVES_BACK);
		}
	}

	/** Behind its little iron door the fire only shows in a glow and a crackle. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT)) {
			return;
		}
		SEEN.put(pos.immutable(), level.getGameTime());
		Direction front = state.getValue(FACING);
		if (random.nextInt(10) == 0) {
			level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS,
					0.4F + random.nextFloat() * 0.3F, 0.7F + random.nextFloat() * 0.3F, false);
		}
		if (random.nextInt(4) == 0) {
			level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + 0.5 + front.getStepX() * 0.52, pos.getY() + 0.3, pos.getZ() + 0.5 + front.getStepZ() * 0.52,
					0.0, 0.005, 0.0);
		}
	}
}
