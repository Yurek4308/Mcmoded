package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Eclipse;
import io.github.yurek4308.livingseasons.Happening;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An eclipse takes the light of the sky away, for daylight sensors, bees and everything else that asks. */
@Mixin(Level.class)
abstract class SkyDarknessMixin {
	@Shadow
	private int skyDarken;

	@Inject(method = "updateSkyBrightness", at = @At("TAIL"))
	private void livingseasons$eclipse(CallbackInfo ci) {
		Level level = (Level) (Object) this;
		if (Happening.ECLIPSE.isOn(level)) {
			skyDarken = Math.max(skyDarken, Eclipse.skyDarkness(level));
		}
	}
}
