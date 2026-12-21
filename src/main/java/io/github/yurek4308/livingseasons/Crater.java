package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** A small round hole with a raised, scorched rim and a glowing rock half buried in the middle. */
public final class Crater {
	static final int RADIUS = 5;
	private static final int DEPTH = 3;
	private static final float RIM = 6.4F;
	private static final float BURNT = 9.5F;
	private static final int ORES = 3;
	/** More than this between the highest and the lowest side, and it would look odd. */
	private static final int STEEPEST = 4;
	/** How far around everything has to be untouched. */
	private static final int UNTOUCHED = 28;

	private Crater() {
	}

	/** @return the lowest free block above the earth, below trees, snow and plants */
	private static int surface(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		while (pos.getY() > level.getMinBuildHeight() && Wilds.isLoose(level.getBlockState(pos.below()))) {
			pos.move(Direction.DOWN);
		}
		return pos.getY();
	}

	/** Whether a meteorite may come down here without hitting anything that matters. */
	public static boolean fits(ServerLevel level, BlockPos near) {
		return isOpenLand(level, near) && Wilds.isUntouched(level, new BlockPos(near.getX(), surface(level, near.getX(), near.getZ()), near.getZ()), UNTOUCHED);
	}

	/** Whether there is nothing but fairly level earth with plants on it. */
	static boolean isOpenLand(ServerLevel level, BlockPos near) {
		int x = near.getX();
		int z = near.getZ();
		if (!Snow.isLoaded(level, x, z)) {
			return false;
		}
		int reach = RADIUS + 2;
		int lowest = surface(level, x, z);
		int highest = lowest;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				if (!Snow.isLoaded(level, x + dx, z + dz)) {
					return false;
				}
				int top = surface(level, x + dx, z + dz);
				lowest = Math.min(lowest, top);
				highest = Math.max(highest, top);
				if (highest - lowest > STEEPEST) {
					return false;
				}
				for (int y = top - DEPTH - 3; y < top; y++) {
					if (!Wilds.isGround(level.getBlockState(pos.set(x + dx, y, z + dz)))) {
						return false;
					}
				}
				for (int y = top; y < top + 8; y++) {
					if (!Wilds.isLoose(level.getBlockState(pos.set(x + dx, y, z + dz)))) {
						return false;
					}
				}
			}
		}
		return true;
	}

	/**
	 * Digs the hole. Anything that is not plain earth or a plant stays as it is, whatever happened since the place was chosen.
	 *
	 * @return the top of the rock
	 */
	public static BlockPos dig(ServerLevel level, BlockPos near, RandomSource random) {
		int x = near.getX();
		int z = near.getZ();
		int middle = surface(level, x, z);
		int reach = Mth.ceil(BURNT);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				float away = Mth.sqrt(dx * dx + dz * dz) + (random.nextFloat() - 0.5F) * 0.7F;
				if (away >= BURNT || !Snow.isLoaded(level, x + dx, z + dz)) {
					continue;
				}
				int top = surface(level, x + dx, z + dz);
				for (int y = top + 1; y >= top; y--) {
					BlockState plant = level.getBlockState(pos.set(x + dx, y, z + dz));
					if (!plant.isAir() && Wilds.isLoose(plant)) {
						level.removeBlock(pos, false);
					}
				}
				if (away <= RADIUS) {
					float part = away / RADIUS;
					int floor = Math.min(top, middle - Math.round(DEPTH * (1.0F - part * part)));
					for (int y = top - 1; y >= floor; y--) {
						remove(level, pos.set(x + dx, y, z + dz));
					}
					top = floor;
				} else if (away <= RIM && Math.abs(top - middle) <= 2 && random.nextInt(5) != 0) {
					// What was thrown out lies around the hole.
					BlockState ground = level.getBlockState(pos.set(x + dx, top - 1, z + dz));
					if (Wilds.isGround(ground) && level.getBlockState(pos.set(x + dx, top, z + dz)).isAir()) {
						level.setBlockAndUpdate(pos, scorched(ground));
						top++;
					}
				}
				BlockState ground = level.getBlockState(pos.set(x + dx, top - 1, z + dz));
				if (!Wilds.isGround(ground)) {
					continue;
				}
				if (away < RIM && random.nextInt(14) == 0) {
					level.setBlockAndUpdate(pos, WonderBlocks.HOT_METEORITE.defaultBlockState().setValue(HotMeteoriteBlock.HEAT, 1 + random.nextInt(2)));
				} else if (away < RIM || random.nextFloat() < (BURNT - away) / (BURNT - RIM)) {
					level.setBlockAndUpdate(pos, scorched(ground));
				}
			}
		}
		return rock(level, new BlockPos(x, middle - DEPTH, z), random);
	}

	private static BlockState scorched(BlockState ground) {
		return ground.is(BlockTags.DIRT) ? SeasonBlocks.SCORCHED_EARTH.defaultBlockState() : ground;
	}

	private static void remove(ServerLevel level, BlockPos pos) {
		if (Wilds.isGround(level.getBlockState(pos))) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
	}

	private static BlockPos rock(ServerLevel level, BlockPos heart, RandomSource random) {
		List<BlockPos> inside = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(heart.offset(-2, -1, -2), heart.offset(2, 1, 2))) {
			double away = Math.sqrt(pos.distSqr(heart));
			BlockState there = level.getBlockState(pos);
			if (away > 1.75 + random.nextFloat() * 0.5 || !Wilds.isGround(there) && !Wilds.isLoose(there) && !there.is(WonderBlocks.HOT_METEORITE)) {
				continue;
			}
			level.setBlockAndUpdate(pos, WonderBlocks.HOT_METEORITE.defaultBlockState()
					.setValue(HotMeteoriteBlock.HEAT, away > 1.5 ? 2 : HotMeteoriteBlock.HOTTEST));
			if (away < 1.2) {
				inside.add(pos.immutable());
			}
		}
		for (int i = 0; i < ORES && !inside.isEmpty(); i++) {
			level.setBlockAndUpdate(inside.remove(random.nextInt(inside.size())), WonderBlocks.METEORIC_ORE.defaultBlockState());
		}
		return heart.above();
	}
}
