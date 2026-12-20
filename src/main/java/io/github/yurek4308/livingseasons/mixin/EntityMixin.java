package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Splashes;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever falls into water splashes. At this moment the game still knows from how high. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Inject(method = "doWaterSplashEffect", at = @At("HEAD"))
	private void livingseasons$splash(CallbackInfo info) {
		Splashes.enter((Entity) (Object) this);
	}
}
