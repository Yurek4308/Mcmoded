package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Storms;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Fighting through a blizzard makes players hungry twice as fast. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float livingseasons$hungrierInBlizzard(float exhaustion) {
		return Storms.isInBlizzard((Player) (Object) this) ? exhaustion * 2.0F : exhaustion;
	}
}
