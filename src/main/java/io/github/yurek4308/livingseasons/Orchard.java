package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Some oaks are apple trees. They blossom white and pink in spring, small green apples hang from them in summer and redden towards
 * autumn, and then they fall. Apples on the ground keep for a few days, then brown and rot away if nobody gathers them.
 */
public final class Orchard {
	private static final int REACH = 24;
	private static final int TRIES = 6;
	/** Apples on one tree, about. */
	private static final int CROWDED = 7;

	public static final Block HANGING_APPLE = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("hanging_apple"),
			new Hanging(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(0.0F).sound(SoundType.CHERRY_SAPLING).noCollission()
					.noOcclusion().randomTicks().pushReaction(PushReaction.DESTROY)));
	public static final Block FALLEN_APPLE = Registry.register(BuiltInRegistries.BLOCK, LivingSeasons.id("fallen_apple"),
			new Fallen(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(0.0F).sound(SoundType.CHERRY_SAPLING).noCollission()
					.noOcclusion().randomTicks().replaceable().pushReaction(PushReaction.DESTROY)));

	private Orchard() {
	}

	/** Makes sure the blocks are there before the game closes its lists. */
	static void init() {
	}

	/** Whether the oak whose leaves are here is an apple tree. Apple trees grow in groves, in a quarter of the land or so. */
	public static boolean isAppleTree(BlockPos leaves) {
		return Noise.smooth(leaves.getX(), leaves.getZ(), 20, 77) > 0.62F;
	}

	public static boolean isAppleTree(BlockGetter level, BlockPos pos) {
		return level.getBlockState(pos).is(Blocks.OAK_LEAVES) && isAppleTree(pos);
	}

	/** How ripe an apple is at this time of the year: 0 a small green one, up to 3 a red one. */
	static int ripeness(float year) {
		return year < 1.35F ? 0 : year < 1.7F ? 1 : year < 2.05F ? 2 : 3;
	}

	/** Whether the apples fall: from the golden autumn on, sooner in a strong wind. */
	static boolean isFallTime(float year) {
		return year > 2.2F && year < 3.6F;
	}

	/** New apples set on the trees near players through the summer. */
	static void tick(ServerLevel level) {
		if (level.getGameTime() % 40L != 0L || !SeasonClock.isRunning() || !SeasonConfig.get().appleTrees) {
			return;
		}
		float year = SeasonClock.year();
		if (year < 1.0F || year > 2.0F) {
			return;
		}
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			for (int i = 0; i < TRIES; i++) {
				BlockPos pos = player.blockPosition().offset(random.nextInt(REACH * 2 + 1) - REACH, random.nextInt(16) - 4, random.nextInt(REACH * 2 + 1) - REACH);
				if (isAppleTree(level, pos) && level.getBlockState(pos.below()).isAir() && SeasonClock.hasSeasons(level.getBiome(pos).value())
						&& countNear(level, pos) < CROWDED) {
					level.setBlockAndUpdate(pos.below(), HANGING_APPLE.defaultBlockState());
				}
			}
		}
	}

	private static int countNear(ServerLevel level, BlockPos pos) {
		int count = 0;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-3, -3, -3), pos.offset(3, 2, 3))) {
			count += level.getBlockState(near).is(HANGING_APPLE) ? 1 : 0;
		}
		return count;
	}

	/** An apple on the tree, hanging from the leaves. */
	public static final class Hanging extends Block {
		public static final MapCodec<Hanging> CODEC = simpleCodec(Hanging::new);
		public static final IntegerProperty RIPE = IntegerProperty.create("ripe", 0, 3);
		private static final VoxelShape[] SHAPES = {Block.box(6.5, 10.0, 6.5, 9.5, 16.0, 9.5), Block.box(6.0, 9.0, 6.0, 10.0, 16.0, 10.0),
				Block.box(5.5, 8.0, 5.5, 10.5, 16.0, 10.5), Block.box(5.5, 8.0, 5.5, 10.5, 16.0, 10.5)};

		public Hanging(Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(RIPE, 0));
		}

		@Override
		protected MapCodec<Hanging> codec() {
			return CODEC;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(RIPE);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return SHAPES[state.getValue(RIPE)];
		}

		@Override
		protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
			return level.getBlockState(pos.above()).is(Blocks.OAK_LEAVES);
		}

		@Override
		protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
			return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
		}

		/** Ripens with the year, and falls when its time has come. */
		@Override
		protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
			if (!SeasonClock.isRunning()) {
				return;
			}
			float year = SeasonClock.year();
			int ripe = state.getValue(RIPE);
			if (year < 1.0F || year > 3.6F) {
				// A leftover from last year withers on the branch.
				level.removeBlock(pos, false);
			} else if (ripeness(year) > ripe) {
				level.setBlockAndUpdate(pos, state.setValue(RIPE, ripe + 1));
			} else if (ripe == 3 && isFallTime(year) && random.nextInt(SeasonClock.windStrength() > 0.5F ? 2 : 5) == 0) {
				drop(level, pos);
			}
		}

		/** Falls to the ground below, and lies there; on water or where there is no room, it rolls away as an apple. */
		static void drop(ServerLevel level, BlockPos pos) {
			level.removeBlock(pos, false);
			BlockPos ground = pos;
			for (int i = 0; i < 24 && level.getBlockState(ground.below()).isAir(); i++) {
				ground = ground.below();
			}
			BlockState lying = FALLEN_APPLE.defaultBlockState();
			if (level.getBlockState(ground).isAir() && lying.canSurvive(level, ground)) {
				level.setBlockAndUpdate(ground, lying);
			} else {
				Block.popResource(level, ground, new ItemStack(Items.APPLE));
			}
			level.playSound(null, ground, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 0.5F, 0.6F);
		}

		/** A ripe apple can be picked by hand. */
		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (state.getValue(RIPE) < 2) {
				return InteractionResult.PASS;
			}
			if (!level.isClientSide) {
				level.removeBlock(pos, false);
				Block.popResource(level, pos, new ItemStack(Items.APPLE));
				level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 0.8F, 1.1F);
				if (player instanceof ServerPlayer picker) {
					SeasonTriggers.happened(picker, "apple_picked");
				}
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
	}

	/** An apple on the ground. Fresh, it can be picked up; it browns, then rots and is gone. */
	public static final class Fallen extends Block {
		public static final MapCodec<Fallen> CODEC = simpleCodec(Fallen::new);
		public static final IntegerProperty ROT = IntegerProperty.create("rot", 0, 2);
		private static final VoxelShape SHAPE = Block.box(5.0, 0.0, 5.0, 11.0, 5.0, 11.0);

		public Fallen(Properties properties) {
			super(properties);
			registerDefaultState(stateDefinition.any().setValue(ROT, 0));
		}

		@Override
		protected MapCodec<Fallen> codec() {
			return CODEC;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
			builder.add(ROT);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return SHAPE;
		}

		@Override
		protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
			return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
		}

		@Override
		protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
			return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
		}

		/** Rots in a few days, faster in the warmth and the wet; snow keeps it. */
		@Override
		protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
			float warm = Climate.outdoorTemperature(level, pos);
			if (warm < 0.0F || random.nextInt(warm > 12.0F || level.isRainingAt(pos.above()) ? 2 : 4) != 0) {
				return;
			}
			int rot = state.getValue(ROT);
			if (rot < 2) {
				level.setBlockAndUpdate(pos, state.setValue(ROT, rot + 1));
			} else {
				// Gone into the soil.
				level.removeBlock(pos, false);
			}
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (!level.isClientSide) {
				level.removeBlock(pos, false);
				if (state.getValue(ROT) < 2) {
					Block.popResource(level, pos, new ItemStack(Items.APPLE));
				}
				level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 0.6F, state.getValue(ROT) < 2 ? 1.0F : 0.6F);
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
	}

	/** Whether it blossoms here now: oaks of the apple groves, in spring. Used for the colours of the leaves. */
	public static float blossom(Biome biome, float year) {
		if (!SeasonConfig.get().appleTrees || !SeasonClock.hasSeasons(biome)) {
			return 0.0F;
		}
		float rise = (year - 0.55F) / 0.12F;
		float fall = (1.12F - year) / 0.12F;
		return Math.max(0.0F, Math.min(1.0F, Math.min(rise, fall)));
	}
}
