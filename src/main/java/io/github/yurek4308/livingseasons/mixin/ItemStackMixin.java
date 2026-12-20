package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Body;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drinks quench thirst, whatever mod they come from. */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
	@Inject(method = "finishUsingItem", at = @At("HEAD"))
	private void livingseasons$quenchThirst(Level level, LivingEntity user, CallbackInfoReturnable<ItemStack> info) {
		if (user instanceof ServerPlayer player) {
			Body.swallow(player, (ItemStack) (Object) this);
		}
	}
}
