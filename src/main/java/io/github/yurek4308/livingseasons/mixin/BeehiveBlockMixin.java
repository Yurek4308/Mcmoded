package io.github.yurek4308.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.yurek4308.livingseasons.Honey;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A bottle filled at a hive holds what the bees have gathered there. */
@Mixin(BeehiveBlock.class)
abstract class BeehiveBlockMixin {
	@ModifyExpressionValue(method = "useItemOn", require = 0, at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack livingseasons$kindOfHoney(ItemStack bottle, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
		return bottle.is(Items.HONEY_BOTTLE) ? Honey.from(level, pos) : bottle;
	}
}
