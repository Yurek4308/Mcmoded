package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A fishing net set in water. Fish swim into it by themselves, the more of them the more open water there is around, and most at
 * dawn and dusk; use the net to take them out. Under the ice it catches burbot and perch, as a line through a hole does.
 */
public class FishingNetBlock extends Block implements SimpleWaterloggedBlock {
	public static final MapCodec<FishingNetBlock> CODEC = simpleCodec(FishingNetBlock::new);
	public static final int MOST_CATCH = 3;
	public static final IntegerProperty CATCH = IntegerProperty.create("catch", 0, MOST_CATCH);
	public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
	private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 15.0, 15.0);
	/** Blocks of water within two blocks of the net before any fish finds it: a puddle catches nothing. */
	public static final int OPEN_WATER = 12;

	public FishingNetBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(CATCH, 0).setValue(WATERLOGGED, true));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(CATCH, WATERLOGGED);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	/** Only into still water. */
	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		FluidState fluid = context.getLevel().getFluidState(context.getClickedPos());
		return fluid.is(Fluids.WATER) && fluid.isSource() ? defaultBlockState() : null;
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return state.getValue(WATERLOGGED);
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
		if (state.getValue(WATERLOGGED)) {
			level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
		}
		return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(WATERLOGGED) && state.getValue(CATCH) < MOST_CATCH;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(WATERLOGGED) && state.getValue(CATCH) < MOST_CATCH && random.nextFloat() < chance(level, pos)) {
			level.setBlock(pos, state.setValue(CATCH, state.getValue(CATCH) + 1), Block.UPDATE_CLIENTS);
		}
	}

	/** How likely a fish swims in at one random tick, which comes about once a minute: one fish every three minutes or so in open water. */
	public static float chance(ServerLevel level, BlockPos pos) {
		int water = 0;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 1, 2))) {
			if (level.getFluidState(near).is(FluidTags.WATER)) {
				water++;
			}
		}
		if (water < OPEN_WATER) {
			return 0.0F;
		}
		float chance = 0.35F * Math.min(1.0F, water / 40.0F);
		long time = level.getDayTime() % 24000L;
		// Fish come up to feed at dawn and at dusk.
		if (time > 22500L || time < 1500L || time > 11500L && time < 13500L) {
			chance *= 1.6F;
		}
		if (level.getBiome(pos).is(BiomeTags.IS_RIVER)) {
			chance *= 1.3F;
		}
		return chance;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		int caught = state.getValue(CATCH);
		if (caught == 0) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel server) {
			for (ItemStack fish : haul(server, pos, player, caught)) {
				if (!player.getInventory().add(fish)) {
					player.drop(fish, false);
				}
			}
			level.setBlock(pos, state.setValue(CATCH, 0), Block.UPDATE_CLIENTS);
			level.playSound(null, pos, SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.BLOCKS, 1.0F, 0.8F);
			level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.6F, 1.2F);
			if (player instanceof ServerPlayer serverPlayer) {
				SeasonTriggers.happened(serverPlayer, "net_catch");
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide());
	}

	/** The fish in the net, as the fishing of the game would give them here: burbot and perch under the ice. */
	public static List<ItemStack> haul(ServerLevel level, BlockPos pos, @Nullable Player player, int caught) {
		LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
				.withParameter(LootContextParams.TOOL, ItemStack.EMPTY);
		if (player != null) {
			params.withLuck(player.getLuck());
		}
		LootTable table = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING_FISH);
		LootParams built = params.create(LootContextParamSets.FISHING);
		List<ItemStack> fish = new ArrayList<>();
		for (int i = 0; i < caught; i++) {
			fish.addAll(table.getRandomItems(built));
		}
		return fish;
	}
}
