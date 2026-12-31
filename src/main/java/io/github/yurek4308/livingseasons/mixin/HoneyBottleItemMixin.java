package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.Honey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every kind of honey does something good of its own. */
@Mixin(HoneyBottleItem.class)
abstract class HoneyBottleItemMixin {
	@Inject(method = "finishUsingItem", at = @At("HEAD"))
	private void livingseasons$help(ItemStack bottle, Level level, LivingEntity eater, CallbackInfoReturnable<ItemStack> info) {
		Honey kind = Honey.in(bottle);
		if (kind != null && !level.isClientSide) {
			kind.help(eater);
		}
		// Any honey sees a cold off.
		if (!level.isClientSide) {
			io.github.yurek4308.livingseasons.Homestead.cure(eater);
		}
	}
}
