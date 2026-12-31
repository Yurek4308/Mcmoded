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
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The cold goes into caves as far as the daylight does. In a frost icicles grow from the roof near the mouth, still water there
 * freezes, and the wet floor turns to glaze. When it thaws, they melt and the cave drips.
 */
public final class CaveFrost {
	/** How far from the player to look, sideways and up or down. */
	private static final int REACH = 14;
	private static final int HIGH = 8;
	private static final int LOOKS = 18;
	/** Below this the cold of the outside air gets in. */
	private static final float FROST = -3.0F;
	private static final float THAW = 1.0F;

	private CaveFrost() {
	}

	/** Whether this place in a cave is near enough to the open that the weather outside reaches it: some daylight, but no sky. */
	public static boolean nearTheMouth(Level level, BlockPos pos) {
		int sky = level.getBrightness(LightLayer.SKY, pos);
		return sky >= 2 && sky <= 13 && !level.canSeeSky(pos);
	}

	static void tick(ServerPlayer player) {
		if (!SeasonConfig.get().caveIce || player.level().dimension() != Level.OVERWORLD || !SeasonClock.isRunning()) {
			return;
		}
		ServerLevel level = player.serverLevel();
		RandomSource random = level.getRandom();
		BlockPos at = player.blockPosition();
		float outside = Climate.outdoorTemperature(level, at);
		boolean frost = outside < FROST;
		boolean thaw = outside > THAW;
		if (!frost && !thaw) {
			return;
		}
		for (int i = 0; i < LOOKS; i++) {
			BlockPos pos = at.offset(random.nextInt(REACH * 2 + 1) - REACH, random.nextInt(HIGH * 2 + 1) - HIGH, random.nextInt(REACH * 2 + 1) - REACH);
			if (!level.isLoaded(pos) || !nearTheMouth(level, pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (frost) {
				freeze(level, pos, state, random);
			} else {
				thaw(level, pos, state, random);
			}
		}
	}

	/** What the frost does to one place near the mouth of a cave; public for the tests. */
	public static void freeze(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
		if (state.is(SeasonBlocks.ICICLE)) {
			if (!state.getValue(IcicleBlock.PLACED) && random.nextInt(3) == 0) {
				Icicles.grow(level, pos, state);
			}
			return;
		}
		if (state.isAir()) {
			BlockPos roof = pos.above();
			BlockState over = level.getBlockState(roof);
			if (level.getBlockState(pos.below()).isAir() && isRock(over) && over.isFaceSturdy(level, roof, Direction.DOWN, SupportType.CENTER) && random.nextInt(2) == 0) {
				// In a hard frost now and then a cluster of frost crystals grows there instead of an icicle.
				boolean crystal = random.nextInt(5) == 0 && Climate.outdoorTemperature(level, pos) < FrostCrystalBlock.GROWS
						&& over.isFaceSturdy(level, roof, Direction.DOWN);
				level.setBlockAndUpdate(pos, crystal ? Adventures.FROST_CRYSTAL.defaultBlockState() : SeasonBlocks.ICICLE.defaultBlockState());
				return;
			}
			BlockPos floor = pos.below();
			if (underRock(level, pos) && isRock(level.getBlockState(floor)) && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP) && random.nextInt(4) == 0
					&& WinterThings.GLAZE.defaultBlockState().canSurvive(level, pos)) {
				// Water that dripped from the roof froze where it fell.
				level.setBlockAndUpdate(pos, WinterThings.GLAZE.defaultBlockState());
			}
			return;
		}
		if (state.is(Blocks.WATER) && state.getFluidState().isSource() && level.getBlockState(pos.above()).isAir() && isRock(level.getBlockState(pos.below()))
				&& underRock(level, pos)) {
			// River ice, the mod's own, so that the thaw melts only what the frost made and leaves the ice of players alone.
			level.setBlockAndUpdate(pos, SeasonBlocks.RIVER_ICE.defaultBlockState());
		}
	}

	/**
	 * Whether the first thing overhead is rock, as in a cave. Under the crown of a tree or the roof of a house the sky is half hidden
	 * too, but nothing should freeze there.
	 */
	private static boolean underRock(Level level, BlockPos pos) {
		BlockPos.MutableBlockPos up = pos.mutable();
		for (int i = 0; i < 12; i++) {
			BlockState over = level.getBlockState(up.move(Direction.UP));
			if (!over.isAir()) {
				return isRock(over);
			}
		}
		return false;
	}

	/** The stone and earth of a cave, not the floor or roof of a house. */
	private static boolean isRock(BlockState state) {
		return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT) || state.is(Blocks.GRAVEL) || state.is(Blocks.CALCITE)
				|| state.is(Blocks.DRIPSTONE_BLOCK) || state.is(BlockTags.SAND);
	}

	/** What the thaw does to one place near the mouth of a cave; public for the tests. */
	public static void thaw(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
		if (state.is(SeasonBlocks.ICICLE) && !state.getValue(IcicleBlock.PLACED)) {
			Icicles.melt(level, pos, state, random);
		} else if (state.is(WinterThings.GLAZE)) {
			level.removeBlock(pos, false);
			level.playSound(null, pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.6F, 1.0F);
		} else if (state.is(SeasonBlocks.RIVER_ICE) && isRock(level.getBlockState(pos.below()))) {
			level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
		}
	}
}
