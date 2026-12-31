package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A bird's nest of twigs on top of a tree. Birds build them when they come back in spring and lay up to three eggs in them,
 * which can be taken; by summer the young have flown, and in autumn the empty nests fall apart.
 */
public class NestBlock extends Block {
	public static final MapCodec<NestBlock> CODEC = simpleCodec(NestBlock::new);
	public static final int MOST_EGGS = 3;
	public static final IntegerProperty EGGS = IntegerProperty.create("eggs", 0, MOST_EGGS);
	private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 4.0, 13.0);
	/** Nests near each other, at most. */
	private static final int MOST_NEAR = 2;

	public NestBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(EGGS, 0));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(EGGS);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockState below = level.getBlockState(pos.below());
		return below.is(BlockTags.LEAVES) || below.isFaceSturdy(level, pos.below(), Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
		return side == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
				: super.updateShape(state, side, neighbour, level, pos, neighbourPos);
	}

	/** Spring: the time of eggs. */
	public static boolean isLaying(float year) {
		return year >= 0.15F && year < 1.25F;
	}

	/** In spring the birds lay; in summer the young fly and the nest stands empty; in autumn it falls apart. */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		float year = SeasonClock.isRunning() ? SeasonClock.year() : 0.5F;
		int eggs = state.getValue(EGGS);
		if (isLaying(year)) {
			if (eggs < MOST_EGGS && random.nextInt(3) == 0) {
				level.setBlockAndUpdate(pos, state.setValue(EGGS, eggs + 1));
			}
		} else if (year < 2.2F) {
			if (eggs > 0) {
				level.setBlockAndUpdate(pos, state.setValue(EGGS, 0));
			}
		} else if (random.nextInt(3) == 0) {
			level.destroyBlock(pos, false);
		}
	}

	/** The eggs can be taken; the birds lay again if it is still spring. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		int eggs = state.getValue(EGGS);
		if (eggs == 0) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			ItemStack taken = new ItemStack(Items.EGG, eggs);
			if (!player.getInventory().add(taken)) {
				player.drop(taken, false);
			}
			level.setBlockAndUpdate(pos, state.setValue(EGGS, 0));
			level.playSound(null, pos, SoundEvents.GRASS_BREAK, SoundSource.BLOCKS, 0.6F, 1.3F);
			if (player instanceof ServerPlayer serverPlayer) {
				SeasonTriggers.happened(serverPlayer, "nest_eggs");
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	/** Now and then in spring a pair of birds builds a nest on top of a tree in a wood near a player. */
	static void build(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		if (!SeasonConfig.get().migratingBirds || !SeasonClock.isRunning() || !isLaying(SeasonClock.year())) {
			return;
		}
		RandomSource random = level.getRandom();
		if (random.nextInt(6) != 0) {
			return;
		}
		int x = player.getBlockX() + random.nextInt(49) - 24;
		int z = player.getBlockZ() + random.nextInt(49) - 24;
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
		place(level, top, random);
	}

	/** A nest here, on top of the leaves of a tree in a wood, unless there are nests close by already. */
	public static boolean place(ServerLevel level, BlockPos top, RandomSource random) {
		BlockState below = level.getBlockState(top.below());
		if (!level.getBlockState(top).isAir() || !below.is(BlockTags.LEAVES) || below.getOptionalValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT).orElse(false)
				|| !level.getBiome(top).is(BiomeTags.IS_FOREST) && !level.getBiome(top).is(BiomeTags.IS_TAIGA)
				|| SeasonClock.isCold(level.getBiome(top).value(), top)) {
			return false;
		}
		int near = 0;
		for (BlockPos pos : BlockPos.betweenClosed(top.offset(-10, -6, -10), top.offset(10, 6, 10))) {
			if (level.getBlockState(pos).is(WildLife.NEST)) {
				near++;
			}
		}
		if (near >= MOST_NEAR) {
			return false;
		}
		level.setBlockAndUpdate(top, WildLife.NEST.defaultBlockState().setValue(EGGS, random.nextInt(2)));
		return true;
	}
}
