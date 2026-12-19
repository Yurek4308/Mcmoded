package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** Soft, wet ground after rain and melting snow. It slows everybody down and dries up in the sun. */
public class MudPuddleBlock extends Block {
	public static final MapCodec<MudPuddleBlock> CODEC = simpleCodec(MudPuddleBlock::new);
	public static final int BIGGEST = 3;
	public static final IntegerProperty SIZE = IntegerProperty.create("size", 1, BIGGEST);
	private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 1.0, 16.0);

	public MudPuddleBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(SIZE, 1));
	}

	@Override
	protected MapCodec<MudPuddleBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SIZE);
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
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
			BlockPos pos, BlockPos neighbourPos) {
		return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
	}

	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
		return List.of(new ItemStack(SeasonItems.MUD_BALL, state.getValue(SIZE)));
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
		// Running through it splashes.
		if (level.isClientSide && entity.onGround() && entity.getDeltaMovement().horizontalDistanceSqr() > 0.008
				&& level.getRandom().nextInt(3) == 0) {
			level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
					entity.getX(), entity.getY() + 0.1, entity.getZ(),
					(level.getRandom().nextDouble() - 0.5) * 0.4, 0.15, (level.getRandom().nextDouble() - 0.5) * 0.4);
		}
	}
}
