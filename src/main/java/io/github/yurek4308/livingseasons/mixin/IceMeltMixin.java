package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Gear;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ice melts in the warmth of summer unless it is kept in an ice house. Left out quietly where ice melts in another way. */
@Mixin(IceBlock.class)
abstract class IceMeltMixin {
	@Inject(method = "randomTick", require = 0, at = @At("HEAD"), cancellable = true)
	private void livingseasons$melt(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (Gear.meltsInTheWarmth(level, pos, state)) {
			level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
			level.neighborChanged(pos, Blocks.WATER, pos);
			info.cancel();
		}
	}
}
