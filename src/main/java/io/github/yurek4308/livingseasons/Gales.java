package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A gale tears branches off the trees and scatters them over the ground, and now and then it fells an old tree: it comes down with
 * a crack the way the wind blows, its trunk lying along the ground and its crown at the end. Only trees that grew by themselves,
 * with no house in the way.
 */
public final class Gales {
	private static final int REACH = 22;
	/** Trunks at least this tall count as old. */
	private static final int OLD = 6;
	/** No more than one tree a few minutes around each player. */
	private static final long BETWEEN_FALLS = 2400L;
	private static final Map<UUID, Long> LAST_FALL = new HashMap<>();

	private Gales() {
	}

	static void forget() {
		LAST_FALL.clear();
	}

	/** How hard the weather blows now, 0 when it is not a gale. */
	static float gale() {
		if (!SeasonClock.isRunning()) {
			return 0.0F;
		}
		float wind = SeasonClock.windStrength();
		Weather weather = SeasonClock.weather();
		boolean stormy = weather == Weather.THUNDERSTORM || weather == Weather.TORNADO || weather == Weather.BLIZZARD
				|| weather == Weather.WINDY && SeasonClock.severity() >= 0.6F;
		return stormy && wind > 0.7F ? (wind - 0.7F) / 0.3F : 0.0F;
	}

	static void tick(ServerPlayer player) {
		if (!SeasonConfig.get().stormDamage || player.level().dimension() != Level.OVERWORLD) {
			return;
		}
		float gale = gale();
		if (gale <= 0.0F) {
			return;
		}
		ServerLevel level = player.serverLevel();
		RandomSource random = level.getRandom();
		BlockPos at = player.blockPosition();
		BlockPos column = at.offset(random.nextInt(REACH * 2 + 1) - REACH, 0, random.nextInt(REACH * 2 + 1) - REACH);
		if (!level.isLoaded(column)) {
			return;
		}
		if (random.nextFloat() < 0.35F + 0.4F * gale) {
			breakBranch(level, column, random);
		}
		long now = level.getGameTime();
		if (gale > 0.5F && random.nextInt(18) == 0 && now - LAST_FALL.getOrDefault(player.getUUID(), -BETWEEN_FALLS) >= BETWEEN_FALLS
				&& column.distManhattan(at) > 6 && fell(level, column, random)) {
			LAST_FALL.put(player.getUUID(), now);
			SeasonTriggers.happened(player, "fallen_tree");
		}
	}

	/** A branch comes off a crown above this column and lands at its foot. */
	public static void breakBranch(ServerLevel level, BlockPos column, RandomSource random) {
		int crown = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) - 1;
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
		BlockPos top = new BlockPos(column.getX(), crown, column.getZ());
		BlockState leaves = level.getBlockState(top);
		if (!(leaves.getBlock() instanceof LeavesBlock) || leaves.getValue(LeavesBlock.PERSISTENT) || crown - ground < 2) {
			return;
		}
		BlockPos land = new BlockPos(column.getX(), ground, column.getZ());
		BlockState branch = ColdThings.FALLEN_BRANCH.defaultBlockState().setValue(FallenBranchBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random));
		if (!level.getBlockState(land).canBeReplaced() || !level.getBlockState(land).getFluidState().isEmpty() || !branch.canSurvive(level, land) || crowded(level, land)) {
			return;
		}
		level.setBlockAndUpdate(land, branch);
		// The crown shakes the snap and some leaves out.
		level.levelEvent(2001, top, Block.getId(leaves));
		level.playSound(null, top, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.9F, 0.7F + random.nextFloat() * 0.3F);
	}

	private static boolean crowded(ServerLevel level, BlockPos land) {
		int branches = 0;
		for (BlockPos pos : BlockPos.betweenClosed(land.offset(-5, -2, -5), land.offset(5, 2, 5))) {
			if (level.getBlockState(pos).is(ColdThings.FALLEN_BRANCH) && ++branches >= 3) {
				return true;
			}
		}
		return false;
	}

	/** Whether something that people built stands near the tree or where it would fall: then the gale leaves it standing. */
	private static boolean nearBuilding(ServerLevel level, BlockPos base, Direction way, int high) {
		BlockPos end = base.relative(way, high + 1);
		BlockPos from = new BlockPos(Math.min(base.getX(), end.getX()) - 3, base.getY() - 1, Math.min(base.getZ(), end.getZ()) - 3);
		BlockPos to = new BlockPos(Math.max(base.getX(), end.getX()) + 3, base.getY() + 4, Math.max(base.getZ(), end.getZ()) + 3);
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			BlockState state = level.getBlockState(pos);
			if (state.hasBlockEntity() || state.is(BlockTags.PLANKS) || state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS) || state.is(BlockTags.DOORS)
					|| state.is(BlockTags.STAIRS) || state.is(BlockTags.SLABS) || state.is(BlockTags.BEDS) || state.is(BlockTags.RAILS)
					|| state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.WOOL) || state.is(net.minecraft.world.level.block.Blocks.GLASS)
					|| state.is(net.minecraft.world.level.block.Blocks.GLASS_PANE) || state.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)
					|| state.is(net.minecraft.world.level.block.Blocks.STONE_BRICKS) || state.is(net.minecraft.world.level.block.Blocks.BRICKS)
					|| state.is(net.minecraft.world.level.block.Blocks.FARMLAND) || state.is(net.minecraft.world.level.block.Blocks.DIRT_PATH)) {
				return true;
			}
		}
		return false;
	}

	/** Fells the tree whose trunk is in this column, if it is an old one that grew by itself and has room to fall. */
	public static boolean fell(ServerLevel level, BlockPos column, RandomSource random) {
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
		BlockPos top = new BlockPos(column.getX(), ground - 1, column.getZ());
		BlockState wood = level.getBlockState(top);
		if (!wood.is(BlockTags.LOGS) || !wood.hasProperty(RotatedPillarBlock.AXIS) || wood.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y) {
			return false;
		}
		BlockPos base = top;
		while (level.getBlockState(base.below()).is(wood.getBlock())) {
			base = base.below();
		}
		int high = top.getY() - base.getY() + 1;
		if (high < OLD || !level.getBlockState(base.below()).is(BlockTags.DIRT) && !level.getBlockState(base.below()).is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK)) {
			return false;
		}
		// A single trunk, not a big tree of four, and a crown of leaves that grew by themselves.
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (level.getBlockState(base.relative(side)).is(BlockTags.LOGS)) {
				return false;
			}
		}
		BlockState leaves = null;
		for (BlockPos pos : BlockPos.betweenClosed(top.offset(-2, -1, -2), top.offset(2, 2, 2))) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof LeavesBlock) {
				if (state.getValue(LeavesBlock.PERSISTENT)) {
					return false;
				}
				leaves = state;
			}
		}
		if (leaves == null) {
			return false;
		}
		Direction way = SeasonClock.wind();
		// It needs room to lie: nothing but grass, snow and flowers where the trunk comes down.
		for (int along = 1; along < high + 2; along++) {
			BlockPos lying = base.relative(way, along);
			BlockState there = level.getBlockState(lying);
			if (!there.canBeReplaced() || !there.getFluidState().isEmpty() || level.getBlockState(lying.below()).canBeReplaced()) {
				return false;
			}
		}
		if (nearBuilding(level, base, way, high)) {
			return false;
		}
		// Down it comes: the trunk and the crown away from where they stood, the stump left. Only the wood joined to this trunk goes, its
		// side branches too, so that a tree beside it of the same kind keeps its own.
		Set<BlockPos> tree = new HashSet<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		next.add(top);
		tree.add(top);
		while (!next.isEmpty() && tree.size() < 96) {
			BlockPos pos = next.poll();
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				if (near.getY() > base.getY() && Math.abs(near.getX() - base.getX()) <= 5 && Math.abs(near.getZ() - base.getZ()) <= 5
						&& level.getBlockState(near).is(wood.getBlock()) && tree.add(near.immutable())) {
					next.add(near.immutable());
				}
			}
		}
		for (BlockPos pos : tree) {
			level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		// Its crown, which would otherwise hang in the air.
		for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, 2, -3), top.offset(3, 3, 3))) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)) {
				level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		for (BlockPos pos : tree) {
			level.blockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR);
		}
		BlockState log = wood.setValue(RotatedPillarBlock.AXIS, way.getAxis());
		for (int along = 1; along < high; along++) {
			level.setBlockAndUpdate(base.relative(way, along), log);
		}
		BlockPos end = base.relative(way, high);
		BlockState fallen = leaves.setValue(LeavesBlock.PERSISTENT, false);
		for (BlockPos pos : BlockPos.betweenClosed(end.offset(-1, 0, -1), end.offset(1, 1, 1))) {
			if (level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos).getFluidState().isEmpty() && (pos.getY() == end.getY() || random.nextBoolean())) {
				level.setBlockAndUpdate(pos, fallen);
			}
		}
		level.levelEvent(2001, base.above(), Block.getId(wood));
		level.playSound(null, base, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.4F, 0.5F);
		level.playSound(null, end, SoundEvents.GENERIC_BIG_FALL, SoundSource.BLOCKS, 2.0F, 0.6F);
		return true;
	}
}
