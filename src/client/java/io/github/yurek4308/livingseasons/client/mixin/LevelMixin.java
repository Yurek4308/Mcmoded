package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws a drizzle thinner than a downpour, with a lighter sky. */
@Mixin(Level.class)
abstract class LevelMixin {
	@Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
	private void livingseasons$rainDensity(float partialTick, CallbackInfoReturnable<Float> cir) {
		if ((Object) this instanceof ClientLevel level && SeasonClock.isRunning() && level.dimension() == Level.OVERWORLD
				&& SeasonClock.weather().wet) {
			cir.setReturnValue(cir.getReturnValueF() * SeasonClock.weather().density(SeasonClock.severity()));
		}
	}
}
