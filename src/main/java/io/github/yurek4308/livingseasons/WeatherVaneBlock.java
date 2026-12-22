package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A weather vane: an arrow on a post that turns its head into the wind and trembles in a gale. Best on a roof, where the wind gets at it. */
public class WeatherVaneBlock extends BaseEntityBlock {
	public static final MapCodec<WeatherVaneBlock> CODEC = simpleCodec(WeatherVaneBlock::new);
	private static final VoxelShape SHAPE = Block.box(6.0, 0.0, 6.0, 10.0, 16.0, 10.0);

	public WeatherVaneBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<WeatherVaneBlock> codec() {
		return CODEC;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new Vane(pos, state);
	}

	/** Nothing to keep; it is only there so that the arrow can be drawn turning. */
	public static final class Vane extends BlockEntity {
		/** Where the arrow points now, in degrees, and how fast it turns; only on the side of the player. */
		public float angle = Float.NaN;
		public float turning;
		public long stepped;

		public Vane(BlockPos pos, BlockState state) {
			super(Gear.WEATHER_VANE_ENTITY, pos, state);
		}
	}
}
