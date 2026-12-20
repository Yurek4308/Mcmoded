package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.WardrobeMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Four places for warm clothes, with a mirror and what they are good for. */
final class WardrobeScreen extends AbstractContainerScreen<WardrobeMenu> {
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/gui/wardrobe.png");
	private static final int TEXT = 0xFF404040;
	private static final int FAINT = 0xFF6E6E6E;

	WardrobeScreen(WardrobeMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = 176;
		imageHeight = 184;
		inventoryLabelY = 91;
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
		if (minecraft != null && minecraft.player != null) {
			InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, leftPos + 9, topPos + 19, leftPos + 73, topPos + 88, 30, 0.0625F,
					mouseX, mouseY, minecraft.player);
		}
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		super.renderLabels(graphics, mouseX, mouseY);
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		int degrees = Math.round(Body.comfortOf(minecraft.player, BodyHud.body().soaked()));
		int felt = Math.round(BodyHud.body().felt());
		int x = 103;
		graphics.drawString(font, Component.translatable("livingseasons.wardrobe.good_for"), x, 20, FAINT, false);
		graphics.drawString(font, Component.translatable("livingseasons.thermometer.degrees", degrees), x, 31, TEXT, false);
		graphics.drawString(font, Component.translatable("livingseasons.wardrobe.outside"), x, 45, FAINT, false);
		graphics.drawString(font, Component.translatable("livingseasons.thermometer.degrees", felt), x, 56, felt < degrees ? 0xFF2F6FC0 : TEXT, false);
		int soaked = Math.round(BodyHud.body().soaked() * 100.0F);
		graphics.drawString(font, soaked < 5 ? Component.translatable("livingseasons.wardrobe.dry")
				: Component.translatable("livingseasons.wardrobe.wet", soaked), x, 72, soaked < 5 ? FAINT : 0xFF2F6FC0, false);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		renderTooltip(graphics, mouseX, mouseY);
	}
}
