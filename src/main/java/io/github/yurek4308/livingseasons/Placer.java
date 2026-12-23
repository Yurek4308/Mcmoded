package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/** Somewhere to build: the world while it is made, or a level in play. Lets the same builder make a hot spring or an igloo in either. */
public interface Placer {
	BlockState get(BlockPos pos);

	void set(BlockPos pos, BlockState state);

	/** Straight into a level, without telling the neighbours, as world generation does. */
	static Placer of(LevelAccessor level) {
		return new Placer() {
			@Override
			public BlockState get(BlockPos pos) {
				return level.getBlockState(pos);
			}

			@Override
			public void set(BlockPos pos, BlockState state) {
				level.setBlock(pos, state, 2);
			}
		};
	}
}
