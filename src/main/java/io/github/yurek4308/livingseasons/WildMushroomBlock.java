package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A mushroom of the woods. It stands for some days and then falls apart, unless a player has put it there. */
public final class WildMushroomBlock extends BushBlock implements GrowsWild {
	/** 0 is a button that has just pushed through the leaves. */
	public static final IntegerProperty AGE = BlockStateProperties.AGE_2;
	private static final int OLDEST = 2;
	private static final int AGING = 10;
	private static final VoxelShape BUTTON = Block.box(4, 0, 4, 12, 5, 12);
	private static final VoxelShape GROWN = Block.box(3, 0, 3, 13, 9, 13);

	private final Wild kind;

	WildMushroomBlock(Wild kind, Properties properties) {
		super(properties);
		this.kind = kind;
		registerDefaultState(stateDefinition.any().setValue(AGE, 1).setValue(WILD, false));
	}

	@Override
	public Wild kind() {
		return kind;
	}

	@Override
	protected MapCodec<? extends BushBlock> codec() {
		return simpleCodec(properties -> new WildMushroomBlock(kind, properties));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AGE, WILD);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(AGE) == 0 ? BUTTON : GROWN;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!state.getValue(WILD)) {
			return;
		}
		if (Forage.isOver(level, pos, kind)) {
			level.removeBlock(pos, false);
		} else if (random.nextInt(AGING) == 0) {
			if (state.getValue(AGE) == OLDEST) {
				level.removeBlock(pos, false);
			} else {
				level.setBlockAndUpdate(pos, state.cycle(AGE));
			}
		}
	}

	/** Mushrooms are picked with the hand. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.mayBuild()) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			level.removeBlock(pos, false);
			popResource(level, pos, Forage.fruit(kind).getDefaultInstance());
			level.playSound(null, pos, SoundEvents.FUNGUS_BREAK, SoundSource.BLOCKS, 0.8F, 1.2F);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
