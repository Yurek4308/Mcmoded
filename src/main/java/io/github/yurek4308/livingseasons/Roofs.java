package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/** Snow on roofs made of stairs. It holds for a while, then the whole slope slides down past the eaves. */
public final class Roofs {
	private static final int LONGEST_SLOPE = 24;
	private static final int DEEPEST_AT_EAVES = 20;

	private Roofs() {
	}

	static boolean isSteep(BlockState state) {
		return state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM;
	}

	/** One more layer lands on the stairs below {@code pos}. */
	public static int addLayer(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) {
			BlockState snow = RoofSnowBlock.on(level.getBlockState(pos.below()));
			if (snow == null) {
				return 0;
			}
			level.setBlockAndUpdate(pos, snow);
			return 1;
		}
		if (!state.is(SeasonBlocks.ROOF_SNOW)) {
			return 0;
		}
		int layers = state.getValue(RoofSnowBlock.LAYERS);
		if (layers < RoofSnowBlock.RESTING_LAYERS) {
			level.setBlockAndUpdate(pos, state.setValue(RoofSnowBlock.LAYERS, layers + 1));
			return 1;
		}
		// A roof that an avalanche has buried cannot shed anything.
		return layers == RoofSnowBlock.RESTING_LAYERS ? slide(level, pos, state.getValue(RoofSnowBlock.FACING)) : 0;
	}

	private static int slide(ServerLevel level, BlockPos start, Direction up) {
		// Find the ridge, then sweep everything down from there.
		BlockPos pos = start;
		BlockPos edge = start;
		for (int i = 0; i < LONGEST_SLOPE && carries(level, pos.relative(up).above(), up); i++) {
			pos = pos.relative(up).above();
		}
		int mass = 0;
		int changes = 0;
		for (int i = 0; i <= LONGEST_SLOPE * 2 && carries(level, pos, up); i++) {
			mass += level.getBlockState(pos).getValue(RoofSnowBlock.LAYERS);
			level.removeBlock(pos, false);
			changes++;
			spray(level, pos, 4);
			edge = pos;
			pos = pos.relative(up.getOpposite()).below();
		}
		// Past the eaves it lands in a heap about three blocks wide.
		for (int i = 0; i < 3 && mass > 0; i++) {
			if (Snow.isLoaded(level, pos.getX(), pos.getZ())) {
				int share = i == 2 ? mass : (mass + 1) / 2;
				int landed = Snow.pour(level, pos.getX(), pos.getZ(), share, DEEPEST_AT_EAVES);
				mass -= landed;
				changes += landed > 0 ? 1 : 0;
				spray(level, Snow.top(level, pos.getX(), pos.getZ()), 12);
			}
			pos = pos.relative(up.getOpposite());
		}
		if (level.getRandom().nextInt(3) == 0) {
			// The slide takes the icicles below the edge with it.
			Icicles.shake(level, edge.below(2), 1);
		}
		level.playSound(null, start, SeasonSounds.ROOF_SLIDE, SoundSource.WEATHER, 1.0F,
				0.9F + level.getRandom().nextFloat() * 0.2F);
		return changes;
	}

	private static boolean carries(ServerLevel level, BlockPos pos, Direction up) {
		BlockState state = level.getBlockState(pos);
		return state.is(SeasonBlocks.ROOF_SNOW) && state.getValue(RoofSnowBlock.FACING) == up
				&& state.getValue(RoofSnowBlock.FORM) != RoofSnowBlock.Form.SLAB;
	}

	private static void spray(ServerLevel level, BlockPos pos, int count) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()),
				pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, count, 0.4, 0.2, 0.4, 0.05);
	}
}
