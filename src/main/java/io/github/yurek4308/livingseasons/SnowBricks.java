package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Bricks cut out of packed snow with a shovel, to build an igloo. Snow holds the warmth of whoever is inside, so an igloo is warm
 * even in a blizzard. The walls stand all winter, also with a fire inside, and melt when the spring comes.
 */
public final class SnowBricks {
	/** How many walls around must be snow for a room to count as an igloo. */
	private static final int WALLS = 4;
	private static final int LOOK = 5;

	private SnowBricks() {
	}

	/** A shovel cuts a block of snow into bricks right where it stands. */
	static InteractionResult cut(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		ItemStack held = player.getItemInHand(hand);
		BlockPos pos = hit.getBlockPos();
		if (!(held.getItem() instanceof ShovelItem) || player.isSpectator() || !player.mayBuild() || !level.getBlockState(pos).is(Blocks.SNOW_BLOCK)) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			level.setBlockAndUpdate(pos, WinterThings.SNOW_BRICKS.defaultBlockState());
			level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 1.0F, 0.8F);
			level.levelEvent(2001, pos, Block.getId(Blocks.SNOW_BLOCK.defaultBlockState()));
			held.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	public static boolean isSnowWall(BlockState state) {
		return state.is(WinterThings.SNOW_BRICKS) || state.is(WinterThings.SNOW_BRICK_STAIRS) || state.is(WinterThings.SNOW_BRICK_SLAB)
				|| state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.PACKED_ICE);
	}

	/** Whether this place lies inside walls of snow: four of the five ways out, up and to every side, end at snow. */
	public static boolean isInIgloo(Level level, BlockPos pos) {
		int walls = 0;
		for (Direction way : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
			for (int step = 1; step <= LOOK; step++) {
				BlockState state = level.getBlockState(pos.relative(way, step));
				if (state.isAir()) {
					continue;
				}
				walls += isSnowWall(state) ? 1 : 0;
				break;
			}
		}
		return walls >= WALLS;
	}

	/** Melts away once it thaws outside, or right next to a fire. A torch inside is fine. */
	static void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (Climate.outdoorTemperature(level, pos) > 2.0F && random.nextInt(3) == 0 || Climate.warmth(level, pos) >= 12.0F) {
			level.levelEvent(2001, pos, Block.getId(state));
			level.removeBlock(pos, false);
		}
	}

	public static final class Bricks extends Block {
		public Bricks(Properties properties) {
			super(properties);
		}

		@Override
		protected boolean isRandomlyTicking(BlockState state) {
			return true;
		}

		@Override
		protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
			SnowBricks.tick(state, level, pos, random);
		}
	}

	public static final class Stairs extends StairBlock {
		public Stairs(BlockState base, Properties properties) {
			super(base, properties);
		}

		@Override
		protected boolean isRandomlyTicking(BlockState state) {
			return true;
		}

		@Override
		protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
			SnowBricks.tick(state, level, pos, random);
		}
	}

	public static final class Slab extends SlabBlock {
		public Slab(Properties properties) {
			super(properties);
		}

		@Override
		protected boolean isRandomlyTicking(BlockState state) {
			return true;
		}

		@Override
		protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
			SnowBricks.tick(state, level, pos, random);
		}
	}
}
