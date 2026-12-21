package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;

/** Tells untouched land from places where somebody lives or has built something. When in doubt, somebody has. */
final class Wilds {
	/** Earth and stone as the world made them. */
	static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, LivingSeasons.id("wild/ground"));
	/** Whatever else grows or lies about outside. */
	static final TagKey<Block> GROWTH = TagKey.create(Registries.BLOCK, LivingSeasons.id("wild/growth"));
	/** Chests, beds, signs and furnaces deeper than this belong to a dungeon or a mine. */
	private static final int CELLAR = 14;
	private static final int FAR_FROM_SPAWN = 80;
	private static final int FAR_FROM_BED = 64;
	private static final int FAR_FROM_PLAYERS = 45;
	private static final int FAR_FROM_FRIENDS = 24;

	private Wilds() {
	}

	static boolean isGround(BlockState state) {
		return state.is(GROUND);
	}

	/** Plants, snow and the like, which nobody will miss. */
	static boolean isLoose(BlockState state) {
		return state.isAir() || state.getFluidState().isEmpty() && (Snow.isSnow(state) || state.canBeReplaced() || state.is(GROWTH)
				|| state.getBlock() instanceof BushBlock && !(state.getBlock() instanceof CropBlock));
	}

	private static boolean isWild(BlockState state) {
		return isGround(state) || isLoose(state) || !state.getFluidState().isEmpty() && state.getFluidState().createLegacyBlock().is(state.getBlock())
				|| state.getBlock() instanceof LeavesBlock || state.getBlock() instanceof BareBranchesBlock || state.is(BlockTags.OVERWORLD_NATURAL_LOGS) || state.is(BlockTags.ICE);
	}

	/** Nobody has built, buried or planted anything in this land, nobody lives here, and nobody is close. */
	static boolean isUntouched(ServerLevel level, BlockPos center, int radius) {
		return isRemote(level, center) && !hasTraces(level, center, radius) && isSurfaceWild(level, center, radius);
	}

	private static boolean isRemote(ServerLevel level, BlockPos center) {
		if (center.closerThan(level.getSharedSpawnPos(), FAR_FROM_SPAWN) || level.isCloseToVillage(center, 3)) {
			return false;
		}
		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			if (player.level() == level && player.blockPosition().closerThan(center, FAR_FROM_PLAYERS)
					|| player.getRespawnDimension() == level.dimension() && player.getRespawnPosition() != null && player.getRespawnPosition().closerThan(center, FAR_FROM_BED)) {
				return false;
			}
		}
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(center).inflate(FAR_FROM_FRIENDS), friend -> friend.hasCustomName()
				|| friend instanceof AbstractVillager || friend instanceof TamableAnimal pet && pet.isTame()).isEmpty();
	}

	/** Chests and other things with contents, also in the cellar, and villages, temples and the like. */
	private static boolean hasTraces(ServerLevel level, BlockPos center, int radius) {
		int reach = (radius + 15) / 16;
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				BlockPos there = center.offset(x * 16, 0, z * 16);
				if (!Snow.isLoaded(level, there.getX(), there.getZ())) {
					return true;
				}
				for (BlockPos thing : level.getChunkAt(there).getBlockEntities().keySet()) {
					if (thing.getY() > center.getY() - CELLAR) {
						return true;
					}
				}
				for (Structure structure : level.structureManager().getAllStructuresAt(there).keySet()) {
					if (structure.step() == GenerationStep.Decoration.SURFACE_STRUCTURES) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean isSurfaceWild(Level level, BlockPos center, int radius) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -radius; x <= radius; x += 2) {
			for (int z = -radius; z <= radius; z += 2) {
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, center.getX() + x, center.getZ() + z) - 1;
				// Two blocks, so that a carpet, a path or a floor below the snow is found as well.
				for (int down = 0; down < 2; down++) {
					if (!isWild(level.getBlockState(pos.set(center.getX() + x, top - down, center.getZ() + z)))) {
						return false;
					}
				}
			}
		}
		return true;
	}
}
