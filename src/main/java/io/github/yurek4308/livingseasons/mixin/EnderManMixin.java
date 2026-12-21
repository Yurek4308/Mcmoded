package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.EndLife;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nobody minds a stare while the stars are falling. */
@Mixin(EnderMan.class)
abstract class EnderManMixin {
	@Inject(method = "isLookingAtMe", at = @At("HEAD"), cancellable = true)
	private void livingseasons$calm(Player player, CallbackInfoReturnable<Boolean> cir) {
		if (EndLife.isCalm(((EnderMan) (Object) this).level())) {
			cir.setReturnValue(false);
		}
	}
}
