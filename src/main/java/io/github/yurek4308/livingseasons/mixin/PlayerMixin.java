package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Climate;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Blizzards and heat waves make players hungry faster. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float livingseasons$hungrierInBadWeather(float exhaustion) {
		return exhaustion * Climate.hunger((Player) (Object) this);
	}
}
