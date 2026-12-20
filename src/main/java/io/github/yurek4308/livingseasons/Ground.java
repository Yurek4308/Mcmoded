package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Where the ground is below the trees. */
public final class Ground {
	private static final int TALLEST_CROWN = 32;

	private Ground() {
	}

	/**
	 * Height of the first free block above the ground, whatever leaves hang over it. Servers know it. Clients are only
	 * told where the crowns end, so they have to look for themselves.
	 */
	public static int height(Level level, int x, int z) {
		if (!level.isClientSide) {
			return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
		for (int i = 0; i < TALLEST_CROWN && pos.getY() > level.getMinBuildHeight(); i++) {
			BlockState state = level.getBlockState(pos);
			if (!(state.getBlock() instanceof LeavesBlock) && (state.blocksMotion() || !state.getFluidState().isEmpty())) {
				break;
			}
			pos.move(Direction.DOWN);
		}
		return pos.getY() + 1;
	}
}
