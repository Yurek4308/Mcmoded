package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * In a hard frost a waterfall freezes: all the running water of it, the falling column and the sheet it spreads into below, turns
 * to ice at once. The springs that feed it stay water but stand still. In the thaw the ice melts and the water runs again.
 */
public final class FrozenFalls {
	private static final int REACH = 24;
	private static final int LOOKS = 20;
	/** Not much more than a waterfall: whatever runs further is a river and freezes otherwise. */
	private static final int MOST = 120;
	private static final int FAR = 16;
	/** The air outside has to be this cold. */
	private static final float HARD_FROST = -6.0F;

	private FrozenFalls() {
	}

	static void tick(ServerPlayer player) {
		if (!SeasonConfig.get().frozenFalls || player.level().dimension() != Level.OVERWORLD || !SeasonClock.isRunning()) {
			return;
		}
		ServerLevel level = player.serverLevel();
		BlockPos at = player.blockPosition();
		if (Climate.outdoorTemperature(level, at) > HARD_FROST) {
			return;
		}
		RandomSource random = level.getRandom();
		for (int i = 0; i < LOOKS; i++) {
			BlockPos pos = at.offset(random.nextInt(REACH * 2 + 1) - REACH, random.nextInt(25) - 12, random.nextInt(REACH * 2 + 1) - REACH);
			if (!level.isLoaded(pos)) {
				continue;
			}
			FluidState fluid = level.getFluidState(pos);
			if (fluid.is(Fluids.FLOWING_WATER) && fluid.getValue(FlowingFluid.FALLING) && Climate.outdoorTemperature(level, pos) <= HARD_FROST) {
				freeze(level, pos);
				return;
			}
		}
	}

	/** Freezes the running water that is joined to this place. */
	public static int freeze(ServerLevel level, BlockPos start) {
		List<BlockPos> found = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		next.add(start);
		seen.add(start);
		while (!next.isEmpty() && found.size() < MOST) {
			BlockPos pos = next.poll();
			FluidState fluid = level.getFluidState(pos);
			if (!fluid.is(Fluids.FLOWING_WATER) || !level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.WATER)) {
				continue;
			}
			found.add(pos);
			for (Direction way : Direction.values()) {
				BlockPos beside = pos.relative(way);
				if (beside.distManhattan(start) <= FAR && seen.add(beside) && level.isLoaded(beside)) {
					next.add(beside);
				}
			}
		}
		if (found.size() < 2) {
			return 0;
		}
		// First look at all of it, then freeze it in one go, so that no water runs off from under the ice while it forms.
		List<BlockState> ice = new ArrayList<>();
		for (BlockPos pos : found) {
			FluidState fluid = level.getFluidState(pos);
			// A column where it fell, and where it poured over an edge into a fall; a sheet where it ran along the ground.
			boolean falling = isFalling(fluid) || isFalling(level.getFluidState(pos.above())) || isFalling(level.getFluidState(pos.below()));
			ice.add(ColdThings.FROZEN_FALL.defaultBlockState().setValue(FrozenFallBlock.FALLING, falling));
		}
		for (int i = 0; i < found.size(); i++) {
			level.setBlock(found.get(i), ice.get(i), Block.UPDATE_CLIENTS);
		}
		level.playSound(null, start, SeasonSounds.ICE_CRACK, SoundSource.BLOCKS, 1.2F, 0.6F);
		return found.size();
	}

	private static boolean isFalling(FluidState fluid) {
		return fluid.is(Fluids.FLOWING_WATER) && fluid.getValue(FlowingFluid.FALLING);
	}
}
