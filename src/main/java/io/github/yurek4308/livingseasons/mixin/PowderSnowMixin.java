package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Skis;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** On skis one stays on top of powder snow, as in leather boots. */
@Mixin(PowderSnowBlock.class)
abstract class PowderSnowMixin {
	@Inject(method = "canEntityWalkOnPowderSnow", at = @At("HEAD"), cancellable = true, require = 0)
	private static void livingseasons$skis(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (Skis.wears(entity)) {
			cir.setReturnValue(true);
		}
	}
}
