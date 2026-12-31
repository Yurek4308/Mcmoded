package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Herds;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In winter most farm animals turn away the food that would make them want young. Left out quietly if the game feeds them in another way. */
@Mixin(Animal.class)
abstract class AnimalBreedMixin {
	@Inject(method = "mobInteract", require = 0, at = @At("HEAD"), cancellable = true)
	private void livingseasons$notInWinter(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> info) {
		if (Herds.turnsAway((Animal) (Object) this, player, player.getItemInHand(hand))) {
			info.setReturnValue(InteractionResult.PASS);
		}
	}
}
