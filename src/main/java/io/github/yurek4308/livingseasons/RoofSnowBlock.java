package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Snow that follows the shape of the stairs or the slab below it. Up to four layers lie there by themselves.
 * Only an avalanche packs more on top, until at eight layers the block is full and normal snow can go on above.
 */
public class RoofSnowBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<RoofSnowBlock> CODEC = simpleCodec(RoofSnowBlock::new);
	/** More than this does not hold on a roof. */
	public static final int RESTING_LAYERS = 4;
	public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
	public static final EnumProperty<Form> FORM = EnumProperty.create("form", Form.class);
	private static final VoxelShape THIN = Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0);

	/** The shape of what lies below. */
	public enum Form implements StringRepresentable {
		STRAIGHT, INNER_LEFT, INNER_RIGHT, OUTER_LEFT, OUTER_RIGHT, SLAB;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	public RoofSnowBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LAYERS, 1)
				.setValue(FORM, Form.STRAIGHT));
	}

	/** The snow that fits on a block, or null if it needs no special shape. */
	static BlockState on(BlockState below) {
		if (below.getBlock() instanceof StairBlock && below.getValue(StairBlock.HALF) == Half.BOTTOM) {
			Form form = switch (below.getValue(StairBlock.SHAPE)) {
				case STRAIGHT -> Form.STRAIGHT;
				case INNER_LEFT -> Form.INNER_LEFT;
				case INNER_RIGHT -> Form.INNER_RIGHT;
				case OUTER_LEFT -> Form.OUTER_LEFT;
				case OUTER_RIGHT -> Form.OUTER_RIGHT;
			};
			return SeasonBlocks.ROOF_SNOW.defaultBlockState().setValue(FACING, below.getValue(StairBlock.FACING))
					.setValue(FORM, form);
		}
		if (below.getBlock() instanceof SlabBlock && below.getValue(SlabBlock.TYPE) == SlabType.BOTTOM) {
			return SeasonBlocks.ROOF_SNOW.defaultBlockState().setValue(FORM, Form.SLAB);
		}
		return null;
	}

	@Override
	protected MapCodec<RoofSnowBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, LAYERS, FORM);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int layers = state.getValue(LAYERS);
		return layers <= RESTING_LAYERS ? THIN : Block.box(0.0, 0.0, 0.0, 16.0, layers * 2.0, 16.0);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int layers = state.getValue(LAYERS);
		return layers <= RESTING_LAYERS ? Shapes.empty() : Block.box(0.0, 0.0, 0.0, 16.0, layers * 2.0 - 2.0, 16.0);
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return on(level.getBlockState(pos.below())) != null;
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
			BlockPos pos, BlockPos neighbourPos) {
		if (direction != Direction.DOWN) {
			return state;
		}
		// Stairs change their shape when a neighbour is placed beside them.
		BlockState fitting = on(neighbour);
		return fitting == null ? Blocks.AIR.defaultBlockState() : fitting.setValue(LAYERS, state.getValue(LAYERS));
	}

	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return new ItemStack(Blocks.SNOW);
	}
}
