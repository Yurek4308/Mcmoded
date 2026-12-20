package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Body;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A splash bottle of water cools down everybody around, even where no river flows. */
@Mixin(ThrownPotion.class)
abstract class ThrownPotionMixin {
	@Inject(method = "applyWater", at = @At("TAIL"))
	private void livingseasons$soakPlayers(CallbackInfo info) {
		ThrownPotion bottle = (ThrownPotion) (Object) this;
		for (ServerPlayer player : bottle.level().getEntitiesOfClass(ServerPlayer.class, bottle.getBoundingBox().inflate(4.0, 2.0, 4.0))) {
			Body.soak(player, (float) Math.max(0.3, 1.0 - bottle.distanceTo(player) / 4.0));
		}
	}
}
