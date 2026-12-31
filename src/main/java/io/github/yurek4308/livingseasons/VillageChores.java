package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * The work of a village through the cold half of the year. In autumn villagers stack firewood against their houses, and through the
 * winter they chop it there: one hears the axe and sees the chips fly. When snow lies on the paths they sweep them clear. In the New
 * Year winter they hang lights on the fir trees and over their doors, and build snowmen by the bell.
 */
public final class VillageChores {
	private static final double AROUND = 40.0;
	private static final String STACKED = "livingseasons.stacked_firewood";
	/** Lit needles around one place on a tree, at most. */
	private static final int MOST_GARLAND = 12;
	/** Snowmen by a bell, at most. */
	public static final int MOST_SNOWMEN = 2;

	private VillageChores() {
	}

	static void tick(ServerLevel level) {
		if (!SeasonConfig.get().villageChores || level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning()) {
			return;
		}
		long time = level.getDayTime() % 24000L;
		if (time < 1000L || time > 11500L) {
			return;   // by day only
		}
		float year = SeasonClock.year();
		boolean cold = year > 2.4F || year < 0.2F;
		boolean festive = Festive.isNow(level);
		RandomSource random = level.getRandom();
		// Each villager once, however many players stand near.
		Set<Villager> villagers = new LinkedHashSet<>();
		for (ServerPlayer player : level.players()) {
			villagers.addAll(level.getEntitiesOfClass(Villager.class, new AABB(player.blockPosition()).inflate(AROUND), Villager::isAlive));
		}
		for (Villager villager : villagers) {
			if (villager.isBaby() || villager.isSleeping() || !villager.onGround()) {
				continue;
			}
			if (sweep(level, villager, random)) {
				continue;
			}
			if (cold && random.nextInt(3) == 0) {
				chop(level, villager, random);
			}
			if (cold && year < 3.3F && year > 2.4F && random.nextInt(250) == 0) {
				stack(level, villager, random);
			}
			if (festive && random.nextInt(10) == 0) {
				celebrate(level, villager, random);
			}
		}
	}

	/** The ground of a path, which the villagers keep clear. */
	private static boolean isPath(BlockState state) {
		return state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE)
				|| state.is(Blocks.STONE_BRICKS) || state.is(BlockTags.PLANKS) || state.is(Blocks.SMOOTH_SANDSTONE) || state.is(Blocks.PACKED_MUD);
	}

	/** Snow on the path at the villager's feet goes onto the side. */
	public static boolean sweep(ServerLevel level, Villager villager, RandomSource random) {
		BlockPos feet = villager.blockPosition().offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
		for (BlockPos pos : new BlockPos[] {feet, feet.above()}) {
			BlockState state = level.getBlockState(pos);
			if (Snow.isSnow(state) && isPath(level.getBlockState(pos.below())) && level.canSeeSky(pos) && random.nextInt(2) == 0) {
				level.levelEvent(2001, pos, Block.getId(state));
				level.removeBlock(pos, false);
				villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				return true;
			}
		}
		return false;
	}

	/** Firewood: logs lying on their side, stacked by a house. */
	private static boolean isFirewood(BlockState state) {
		return state.is(BlockTags.LOGS_THAT_BURN) && state.hasProperty(RotatedPillarBlock.AXIS) && state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y;
	}

	/** Next to a woodpile, a villager chops: the sound of the axe and flying chips. */
	private static void chop(ServerLevel level, Villager villager, RandomSource random) {
		BlockPos at = villager.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) {
			BlockState state = level.getBlockState(pos);
			if (isFirewood(state)) {
				villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
				level.playSound(null, pos, SoundEvents.AXE_STRIP, SoundSource.NEUTRAL, 0.7F, 0.8F + random.nextFloat() * 0.3F);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.05);
				return;
			}
		}
	}

	/** In autumn a villager stacks a little woodpile against the wall of a house nearby, if there is none close. */
	public static void stack(ServerLevel level, Villager villager, RandomSource random) {
		BlockPos at = villager.blockPosition();
		// Only in a village, and one woodpile in a villager's life, so that nobody farms logs off a villager kept by a wall.
		if (villager.getTags().contains(STACKED) || !level.isVillage(at)) {
			return;
		}
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-10, -2, -10), at.offset(10, 3, 10))) {
			if (isFirewood(level.getBlockState(pos))) {
				return;
			}
		}
		for (int tries = 0; tries < 12; tries++) {
			BlockPos spot = at.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
			if (!level.getBlockState(spot).isAir() || !level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)
					|| isPath(level.getBlockState(spot.below())) || level.getBlockState(spot.below()).is(Blocks.FARMLAND)) {
				continue;
			}
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockState wall = level.getBlockState(spot.relative(side));
				if (!isWall(wall) || !isWall(level.getBlockState(spot.relative(side).above()))) {
					continue;
				}
				// Along the wall, two logs side by side and one on top.
				Direction along = side.getClockWise();
				BlockState log = logFor(level.getBiome(spot)).defaultBlockState().setValue(RotatedPillarBlock.AXIS, along.getAxis());
				BlockPos second = spot.relative(along);
				level.setBlockAndUpdate(spot, log);
				if (level.getBlockState(second).isAir() && level.getBlockState(second.below()).isFaceSturdy(level, second.below(), Direction.UP)) {
					level.setBlockAndUpdate(second, log);
				}
				if (level.getBlockState(spot.above()).isAir()) {
					level.setBlockAndUpdate(spot.above(), log);
				}
				level.playSound(null, spot, SoundEvents.WOOD_PLACE, SoundSource.NEUTRAL, 1.0F, 0.9F);
				villager.addTag(STACKED);
				return;
			}
		}
	}

	/** Something for the holidays: lights on a fir tree or over a door, or a snowman by the bell. Only in a village. */
	public static boolean celebrate(ServerLevel level, Villager villager, RandomSource random) {
		if (!level.isVillage(villager.blockPosition())) {
			return false;
		}
		return switch (random.nextInt(3)) {
			case 0 -> dressTree(level, villager, random);
			case 1 -> hangLights(level, villager, random);
			default -> buildSnowman(level, villager, random);
		};
	}

	/** Winds lights through the outer needles of a spruce near the villager. */
	public static boolean dressTree(ServerLevel level, Villager villager, RandomSource random) {
		BlockPos at = villager.blockPosition();
		int dressed = 0;
		for (int tries = 0; tries < 40 && dressed < 3; tries++) {
			BlockPos pos = at.offset(random.nextInt(21) - 10, random.nextInt(14) - 1, random.nextInt(21) - 10);
			BlockState state = level.getBlockState(pos);
			if (!state.is(Blocks.SPRUCE_LEAVES) || !isOuter(level, pos)) {
				continue;
			}
			int near = 0;
			for (BlockPos other : BlockPos.betweenClosed(pos.offset(-3, -3, -3), pos.offset(3, 3, 3))) {
				if (level.getBlockState(other).is(HomeThings.GARLAND)) {
					near++;
				}
			}
			if (near >= MOST_GARLAND) {
				continue;
			}
			level.setBlockAndUpdate(pos, GarlandLeavesBlock.decorated(state));
			villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			dressed++;
		}
		if (dressed > 0) {
			level.playSound(null, villager.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.6F, 1.2F + random.nextFloat() * 0.3F);
		}
		return dressed > 0;
	}

	/** Leaves on the outside of a tree, with open air beside or above them. */
	private static boolean isOuter(ServerLevel level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			if (side != Direction.DOWN && level.getBlockState(pos.relative(side)).isAir()) {
				return true;
			}
		}
		return false;
	}

	/** Hangs a string of lights on the wall over the outer side of a door nearby, if it has none yet. */
	public static boolean hangLights(ServerLevel level, Villager villager, RandomSource random) {
		BlockPos at = villager.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-8, -2, -8), at.offset(8, 3, 8))) {
			BlockState door = level.getBlockState(pos);
			if (!(door.getBlock() instanceof DoorBlock) || door.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
				continue;
			}
			BlockPos over = pos.above(2);
			Direction facing = door.getValue(DoorBlock.FACING);
			for (Direction out : new Direction[] {facing, facing.getOpposite()}) {
				// The outer side is the one under the open sky.
				if (!Climate.isOutside(level, pos.relative(out)) && !Climate.isOutside(level, pos.relative(out, 2))) {
					continue;
				}
				BlockPos front = over.relative(out);
				BlockState there = level.getBlockState(front);
				if (there.is(HomeThings.STRING_LIGHTS)) {
					break;
				}
				if (!there.isAir() || !level.getBlockState(over).isFaceSturdy(level, over, out)) {
					break;
				}
				level.setBlockAndUpdate(front, StringLightsBlock.hungFor(out));
				for (Direction along : new Direction[] {out.getClockWise(), out.getCounterClockWise()}) {
					BlockPos side = front.relative(along);
					BlockPos wall = over.relative(along);
					if (level.getBlockState(side).isAir() && level.getBlockState(wall).isFaceSturdy(level, wall, out)) {
						level.setBlockAndUpdate(side, StringLightsBlock.hungFor(out));
					}
				}
				villager.getLookControl().setLookAt(front.getX() + 0.5, front.getY() + 0.5, front.getZ() + 0.5);
				level.playSound(null, front, SoundEvents.CHAIN_PLACE, SoundSource.NEUTRAL, 0.7F, 1.3F);
				return true;
			}
		}
		return false;
	}

	/** Builds a snowman on the snow near the bell of the village, looking at it, if there are not two there yet. */
	public static boolean buildSnowman(ServerLevel level, Villager villager, RandomSource random) {
		Optional<BlockPos> found = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), villager.blockPosition(), 48, PoiManager.Occupancy.ANY);
		if (found.isEmpty()) {
			return false;
		}
		BlockPos bell = found.get();
		int built = 0;
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-9, -3, -9), bell.offset(9, 3, 9))) {
			if (level.getBlockState(pos).is(HomeThings.SNOWMAN)) {
				built++;
			}
		}
		if (built >= MOST_SNOWMEN) {
			return false;
		}
		for (int tries = 0; tries < 16; tries++) {
			int dx = random.nextInt(13) - 6;
			int dz = random.nextInt(13) - 6;
			if (Math.abs(dx) < 3 && Math.abs(dz) < 3) {
				continue;
			}
			int x = bell.getX() + dx;
			int z = bell.getZ() + dz;
			BlockPos spot = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Snow.isSnow(level.getBlockState(spot.below())) && !level.getBlockState(spot.below()).is(Blocks.SNOW_BLOCK)) {
				spot = spot.below();
			}
			BlockState here = level.getBlockState(spot);
			boolean snowy = Snow.isSnow(here) || level.getBlockState(spot.below()).is(Blocks.SNOW_BLOCK) && here.isAir();
			if (!snowy || Math.abs(spot.getY() - bell.getY()) > 3 || !level.getBlockState(spot.above()).isAir()
					|| isPath(level.getBlockState(spot.below()))) {
				continue;
			}
			BlockState snowman = HomeThings.SNOWMAN.defaultBlockState()
					.setValue(SnowmanBlock.FACING, Direction.getNearest(-dx, 0, -dz));
			if (!snowman.canSurvive(level, spot) || SnowmanBlock.isTooWarm(level, spot)) {
				continue;
			}
			level.setBlockAndUpdate(spot, snowman);
			level.playSound(null, spot, SoundEvents.SNOW_PLACE, SoundSource.NEUTRAL, 1.0F, 0.8F);
			villager.getLookControl().setLookAt(spot.getX() + 0.5, spot.getY() + 1.0, spot.getZ() + 0.5);
			return true;
		}
		return false;
	}

	/** The wall of a house: a full block of what villages are built of. Not logs, which might be a tree. */
	private static boolean isWall(BlockState state) {
		return state.is(BlockTags.PLANKS) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS)
				|| state.is(Blocks.SANDSTONE) || state.is(Blocks.CUT_SANDSTONE) || state.is(BlockTags.TERRACOTTA) || state.is(Blocks.MUD_BRICKS)
				|| state.is(Blocks.WHITE_TERRACOTTA) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.SNOW_BLOCK);
	}

	private static Block logFor(Holder<Biome> biome) {
		if (biome.is(BiomeTags.IS_TAIGA) || biome.value().getBaseTemperature() < 0.15F) {
			return Blocks.SPRUCE_LOG;
		}
		if (biome.is(BiomeTags.IS_SAVANNA)) {
			return Blocks.ACACIA_LOG;
		}
		return Blocks.OAK_LOG;
	}
}
