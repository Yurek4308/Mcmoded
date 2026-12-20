package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.Lining;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A tuft of wool, a piece of fur or an ice cube in the corner of lined armour. */
@Mixin(GuiGraphics.class)
abstract class GuiGraphicsMixin {
	@Unique
	private static final ResourceLocation LIVINGSEASONS$TUFTS = LivingSeasons.id("textures/gui/lining.png");

	@Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void livingseasons$showLining(Font font, ItemStack stack, int x, int y, String text, CallbackInfo info) {
		Lining lining = stack.isEmpty() ? null : Lining.in(stack);
		if (lining != null) {
			((GuiGraphics) (Object) this).blit(LIVINGSEASONS$TUFTS, x + 9, y, 200, lining.kind().ordinal() * 7.0F, 0.0F, 7, 7, 21, 7);
		}
	}
}
