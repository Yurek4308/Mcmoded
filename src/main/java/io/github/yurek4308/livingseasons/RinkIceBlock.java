package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A rink: still, shallow water on flat ground that froze smooth. It is more slippery than any other ice, so on skates one flies
 * over it. When it thaws it turns back into the water it was.
 */
public class RinkIceBlock extends IceBlock {
	public static final MapCodec<RinkIceBlock> CODEC = simpleCodec(RinkIceBlock::new);

	public RinkIceBlock(Properties properties) {
		super(properties);
	}

	@Override
	public MapCodec<? extends IceBlock> codec() {
		return CODEC;
	}

	/**
	 * Whether this water is shallow enough to freeze into a rink: a source with firm ground right under it, and no deep water close by,
	 * so that a pond flooded on purpose becomes a rink but the shallow edge of a lake or a river freezes like the rest of it.
	 */
	public static boolean wouldBeRink(ServerLevel level, BlockPos water) {
		if (!SeasonConfig.get().rinks) {
			return false;
		}
		BlockPos ground = water.below();
		BlockState under = level.getBlockState(ground);
		if (!under.getFluidState().isEmpty() || !under.isFaceSturdy(level, ground, net.minecraft.core.Direction.UP)
				|| under.is(Blocks.ICE) || under.is(SeasonBlocks.RIVER_ICE)) {
			return false;
		}
		for (BlockPos near : BlockPos.betweenClosed(ground.offset(-2, 0, -2), ground.offset(2, 0, 2))) {
			if (!level.getFluidState(near).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (Climate.outdoorTemperature(level, pos.above()) > 1.0F || Climate.warmth(level, pos) >= Climate.MELTING) {
			level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
		}
	}
}
