package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.RoofSnowBlock;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets deep snow continue above a full block of this mod's own snow, and keeps it bright. */
@Mixin(SnowLayerBlock.class)
abstract class SnowLayerBlockMixin {
	/** A full block of snow is as bright as the snow around it. Otherwise every dip in a field of snow looks like a dark pit. */
	@Inject(method = "getShadeBrightness", at = @At("RETURN"), cancellable = true, require = 0)
	private void livingseasons$brightSnow(BlockState state, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		if (cir.getReturnValue() < 0.8F) {
			cir.setReturnValue(0.8F);
		}
	}

	@Inject(method = "canSurvive", at = @At("RETURN"), cancellable = true)
	private void livingseasons$standOnOtherSnow(BlockState state, LevelReader level, BlockPos pos,
			CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValue()) {
			BlockState below = level.getBlockState(pos.below());
			if ((below.getBlock() instanceof SnowyPlantBlock || below.getBlock() instanceof RoofSnowBlock)
					&& below.getValue(SnowLayerBlock.LAYERS) == 8) {
				cir.setReturnValue(true);
			}
		}
	}
}
