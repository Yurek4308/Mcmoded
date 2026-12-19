package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Fallen leaves, one to eight layers deep. Deep piles break a fall. */
public class LeafPileBlock extends Block {
	public static final MapCodec<LeafPileBlock> CODEC = simpleCodec(LeafPileBlock::new);
	public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
	public static final int MAX_LAYERS = 8;
	public static final EnumProperty<LeafKind> KIND = EnumProperty.create("kind", LeafKind.class);

	public LeafPileBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LAYERS, 1).setValue(KIND, LeafKind.ORANGE));
	}

	@Override
	protected MapCodec<LeafPileBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LAYERS, KIND);
	}

	private static VoxelShape slab(int layers) {
		return layers <= 0 ? Shapes.empty() : Block.box(0.0, 0.0, 0.0, 16.0, layers * 2.0, 16.0);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return slab(state.getValue(LAYERS));
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return slab(state.getValue(LAYERS) - 1);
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
	protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
		int layers = state.getValue(LAYERS);
		if (context.getItemInHand().is(asItem())) {
			return layers < MAX_LAYERS;
		}
		return layers <= 2;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState there = context.getLevel().getBlockState(context.getClickedPos());
		if (there.is(this)) {
			return there.setValue(LAYERS, Math.min(MAX_LAYERS, there.getValue(LAYERS) + 1));
		}
		return super.getStateForPlacement(context);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
		float damage = Math.max(0.0F, 1.0F - state.getValue(LAYERS) * 0.25F);
		entity.causeFallDamage(distance, damage, level.damageSources().fall());
		if (level instanceof ServerLevel server && distance > 1.5F) {
			server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
					entity.getX(), entity.getY() + 0.2, entity.getZ(), 40, 0.6, 0.4, 0.6, 0.15);
			server.playSound(null, pos, SeasonSounds.LEAVES, SoundSource.BLOCKS, 1.0F, 1.0F);
		}
	}
}
