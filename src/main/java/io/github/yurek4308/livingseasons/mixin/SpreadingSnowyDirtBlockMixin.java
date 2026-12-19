package io.github.yurek4308.livingseasons.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In vanilla, grass under two or more layers of snow dies. Here it survives the winter. */
@Mixin(SpreadingSnowyDirtBlock.class)
abstract class SpreadingSnowyDirtBlockMixin {
	@Inject(method = "canBeGrass", at = @At("HEAD"), cancellable = true)
	private static void livingseasons$surviveUnderSnow(BlockState state, LevelReader level, BlockPos pos,
			CallbackInfoReturnable<Boolean> cir) {
		if (level.getBlockState(pos.above()).getBlock() instanceof SnowLayerBlock) {
			cir.setReturnValue(true);
		}
	}
}
