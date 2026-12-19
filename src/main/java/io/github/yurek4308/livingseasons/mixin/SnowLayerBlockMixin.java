package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets deep snow continue above a block of snow that has a plant inside. */
@Mixin(SnowLayerBlock.class)
abstract class SnowLayerBlockMixin {
	@Inject(method = "canSurvive", at = @At("RETURN"), cancellable = true)
	private void livingseasons$standOnSnowyPlants(BlockState state, LevelReader level, BlockPos pos,
			CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValue()) {
			BlockState below = level.getBlockState(pos.below());
			if (below.getBlock() instanceof SnowyPlantBlock && below.getValue(SnowLayerBlock.LAYERS) == 8) {
				cir.setReturnValue(true);
			}
		}
	}
}
