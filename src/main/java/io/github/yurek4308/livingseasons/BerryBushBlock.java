package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Wild berries. After picking, the plant flowers and bears again while its season lasts. One that a player has dug up
 * with shears and planted in the garden comes back every year.
 */
public final class BerryBushBlock extends BushBlock implements GrowsWild, BonemealableBlock {
	/** Leaves, flowers, berries. */
	public static final IntegerProperty AGE = BlockStateProperties.AGE_2;
	public static final int RIPE = 2;
	private static final int RIPENING = 6;
	private static final VoxelShape LOW = Block.box(2, 0, 2, 14, 7, 14);
	private static final VoxelShape SMALL = Block.box(2, 0, 2, 14, 11, 14);
	private static final VoxelShape TALL = Block.box(1, 0, 1, 15, 15, 15);

	private final Wild kind;

	BerryBushBlock(Wild kind, Properties properties) {
		super(properties);
		this.kind = kind;
		registerDefaultState(stateDefinition.any().setValue(AGE, 0).setValue(WILD, false));
	}

	@Override
	public Wild kind() {
		return kind;
	}

	@Override
	protected MapCodec<? extends BushBlock> codec() {
		return simpleCodec(properties -> new BerryBushBlock(kind, properties));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AGE, WILD);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return kind == Wild.WILD_STRAWBERRY ? LOW : kind == Wild.BLUEBERRY ? SMALL : TALL;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(WILD) && Forage.isOver(level, pos, kind)) {
			level.removeBlock(pos, false);
		} else if (!kind.bears(SeasonClock.year())) {
			if (state.getValue(AGE) == RIPE) {
				level.setBlockAndUpdate(pos, state.setValue(AGE, 0));
			}
		} else if (state.getValue(AGE) < RIPE && random.nextInt(RIPENING) == 0) {
			level.setBlockAndUpdate(pos, state.cycle(AGE));
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (state.getValue(AGE) < RIPE) {
			return super.useWithoutItem(state, level, pos, player, hit);
		}
		if (!level.isClientSide) {
			popResource(level, pos, new ItemStack(Forage.fruit(kind), 2 + level.random.nextInt(2)));
			level.setBlockAndUpdate(pos, state.setValue(AGE, 0));
			level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0F, 0.9F + level.random.nextFloat() * 0.3F);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
		return state.getValue(AGE) < RIPE && kind.bears(SeasonClock.year());
	}

	@Override
	public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
		return true;
	}

	@Override
	public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
		level.setBlockAndUpdate(pos, state.cycle(AGE));
	}
}
