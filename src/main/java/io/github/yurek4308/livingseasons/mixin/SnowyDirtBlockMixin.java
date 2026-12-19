package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Grass blocks get white sides below every plant in snow, also below plants from other mods. */
@Mixin(SnowyDirtBlock.class)
abstract class SnowyDirtBlockMixin {
	@Inject(method = "isSnowySetting", at = @At("HEAD"), cancellable = true)
	private static void livingseasons$snowyPlants(BlockState above, CallbackInfoReturnable<Boolean> cir) {
		if (above.getBlock() instanceof SnowyPlantBlock) {
			cir.setReturnValue(true);
		}
	}
}
