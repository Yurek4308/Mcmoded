package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Turns rain into snow where winter makes it cold enough. */
@Mixin(Biome.class)
abstract class BiomeMixin {
	@Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
	private void livingseasons$snowInWinter(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
		if (cir.getReturnValue() == Biome.Precipitation.RAIN && SeasonClock.isCold((Biome) (Object) this, pos)) {
			cir.setReturnValue(Biome.Precipitation.SNOW);
		}
	}
}
