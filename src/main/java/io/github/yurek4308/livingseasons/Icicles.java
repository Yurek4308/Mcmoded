package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/** Where icicles hang, how they grow in the frost and how they come down when it thaws. */
public final class Icicles {
	/** Roofs thicker than this have no eaves. */
	private static final int THICKEST_ROOF = 3;
	/** Further away nobody sees them fall, so they just melt. */
	private static final double WITNESSES = 48.0;
	/** Between the crack and the fall, time enough to jump aside. */
	private static final int WARNING_TICKS = 14;
	private static final int SHAKEN_RADIUS = 7;

	private Icicles() {
	}

	/** The space below the edge of a roof whose top is here, or null. */
	@Nullable
	private static BlockPos below(ServerLevel level, BlockPos top) {
		BlockPos.MutableBlockPos pos = top.mutable();
		for (int i = 0; i <= THICKEST_ROOF; i++) {
			BlockState state = level.getBlockState(pos.move(Direction.DOWN));
			if (state.isAir() || state.is(SeasonBlocks.ICICLE)) {
				return i == 0 ? null : pos.immutable();
			}
			if (state.is(BlockTags.LEAVES) || !state.getFluidState().isEmpty()) {
				return null;
			}
		}
		return null;
	}

	/** Looks at one column of the world whose surface is at {@code top}. */
	static int tickColumn(ServerLevel level, BlockPos top, RandomSource random, boolean cold) {
		BlockPos pos = below(level, top);
		if (pos == null) {
			return 0;
		}
		BlockState state = level.getBlockState(pos);
		if (!state.is(SeasonBlocks.ICICLE)) {
			return cold && SeasonConfig.get().icicles && random.nextInt(2) == 0 ? begin(level, pos) : 0;
		}
		if (state.getValue(IcicleBlock.PLACED)) {
			return 0;
		}
		if (!cold || !SeasonConfig.get().icicles) {
			return melt(level, pos, state, random);
		}
		if (Climate.warmth(level, pos) >= Climate.MELTING) {
			return melt(level, pos, state, random);
		}
		if (state.getValue(IcicleBlock.LENGTH) >= IcicleBlock.LONG && random.nextInt(600) == 0) {
			// Now and then one gets too heavy.
			crack(level, pos);
			return 1;
		}
		return random.nextInt(3) == 0 ? grow(level, pos, state) : 0;
	}

	private static int begin(ServerLevel level, BlockPos pos) {
		if (longest(pos) == 0 || !level.getBlockState(pos.below()).isAir() || !isEdge(level, pos) || Climate.warmth(level, pos) >= Climate.MELTING
				|| !level.getBlockState(pos.above()).isFaceSturdy(level, pos.above(), Direction.DOWN, SupportType.CENTER)) {
			return 0;
		}
		level.setBlockAndUpdate(pos, SeasonBlocks.ICICLE.defaultBlockState());
		return 1;
	}

	private static int grow(ServerLevel level, BlockPos pos, BlockState state) {
		int length = state.getValue(IcicleBlock.LENGTH);
		int longest = longest(pos);
		if (length < Math.min(longest, IcicleBlock.LONG)) {
			level.setBlockAndUpdate(pos, state.setValue(IcicleBlock.LENGTH, length + 1));
			return 1;
		}
		BlockPos below = pos.below();
		BlockState tail = level.getBlockState(below);
		if (longest > IcicleBlock.LONG && length == IcicleBlock.LONG && tail.isAir() && level.getBlockState(below.below()).isAir()) {
			level.setBlockAndUpdate(below, SeasonBlocks.ICICLE.defaultBlockState().setValue(IcicleBlock.TAIL, true));
			return 1;
		}
		if (length == IcicleBlock.ENDLESS && tail.is(SeasonBlocks.ICICLE) && tail.getValue(IcicleBlock.LENGTH) < longest - IcicleBlock.LONG) {
			level.setBlockAndUpdate(below, tail.setValue(IcicleBlock.LENGTH, tail.getValue(IcicleBlock.LENGTH) + 1));
			return 1;
		}
		return 0;
	}

	/** Nobody is hurt by what melts out of sight. Near players about half of them fall. */
	private static int melt(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
		boolean seen = level.hasNearbyAlivePlayer(pos.getX(), pos.getY(), pos.getZ(), WITNESSES);
		if (!seen) {
			remove(level, pos);
			return 1;
		}
		if (random.nextInt(3) == 0) {
			crack(level, pos);
			return 1;
		}
		BlockPos end = level.getBlockState(pos.below()).is(SeasonBlocks.ICICLE) ? pos.below() : pos;
		BlockState tip = level.getBlockState(end);
		int length = tip.getValue(IcicleBlock.LENGTH);
		if (random.nextInt(2) == 0) {
			if (length > 1) {
				level.setBlockAndUpdate(end, tip.setValue(IcicleBlock.LENGTH, length - 1));
			} else {
				level.removeBlock(end, false);
			}
			return 1;
		}
		return 0;
	}

	private static void remove(ServerLevel level, BlockPos pos) {
		if (level.getBlockState(pos.below()).is(SeasonBlocks.ICICLE)) {
			level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		level.removeBlock(pos, false);
	}

	/** A crack to be heard, and a moment later it falls. */
	private static void crack(ServerLevel level, BlockPos pos) {
		if (!level.getBlockTicks().hasScheduledTick(pos, SeasonBlocks.ICICLE)) {
			level.playSound(null, pos, SeasonSounds.ICE_CRACK, SoundSource.BLOCKS, 0.7F, 1.5F + level.getRandom().nextFloat() * 0.3F);
			level.scheduleTick(pos, SeasonBlocks.ICICLE, WARNING_TICKS);
		}
	}

	/** A blast, or snow that thunders down a roof, brings down every icicle around. */
	public static void shake(ServerLevel level, BlockPos center, int radius) {
		RandomSource random = level.getRandom();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(SeasonBlocks.ICICLE) && !state.getValue(IcicleBlock.TAIL) && pos.distSqr(center) <= radius * radius) {
				level.scheduleTick(pos.immutable(), SeasonBlocks.ICICLE, 1 + random.nextInt(6));
			}
		}
	}

	public static void shakeByBlast(ServerLevel level, BlockPos center) {
		shake(level, center, SHAKEN_RADIUS);
	}

	/** Water only drips from them in the thaw, or at noon on a sunny day. */
	static boolean drips(Level level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning()) {
			return false;
		}
		return Climate.outdoorTemperature(level, pos) > 0.5F || level.getRandom().nextInt(6) == 0 && Climate.sun(level, pos.above(2)) > 0.6F;
	}

	/** Whether the open sky begins right beside this place. */
	private static boolean isEdge(ServerLevel level, BlockPos pos) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos beside = pos.relative(side);
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, beside.getX(), beside.getZ()) <= pos.getY()) {
				return true;
			}
		}
		return false;
	}

	/** How long it may get here, 0 to 6 steps. Always the same for the same place, so that they look like a row of teeth. */
	private static int longest(BlockPos pos) {
		int dice = (int) Math.floorMod(Mth.getSeed(pos) >> 8, 100L);
		return dice < 30 ? 0 : dice < 48 ? 1 : dice < 66 ? 2 : dice < 86 ? 3 : dice < 93 ? 4 : dice < 97 ? 5 : 6;
	}
}
