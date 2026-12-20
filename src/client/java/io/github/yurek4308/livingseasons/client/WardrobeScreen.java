package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.BodyPayload;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.WardrobeMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;

/** The places for clothes, with a mirror and what they are good for. */
final class WardrobeScreen extends AbstractContainerScreen<WardrobeMenu> {
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/gui/wardrobe.png");
	private static final int TEXT = 0xFF404040;
	private static final int FAINT = 0xFF6E6E6E;

	WardrobeScreen(WardrobeMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = 176;
		imageHeight = 202;
		inventoryLabelY = 109;
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
		if (BodyHud.body().felt() > 18.0F) {
			graphics.blit(TEXTURE, leftPos + 7, topPos + 17, imageWidth, 0, 67, 90);
		}
		if (minecraft != null && minecraft.player != null) {
			InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, leftPos + 9, topPos + 19, leftPos + 73, topPos + 106, 37, 0.0625F,
					mouseX, mouseY, minecraft.player);
		}
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		super.renderLabels(graphics, mouseX, mouseY);
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		BodyPayload body = BodyHud.body();
		int coldest = Math.round(Body.comfortOf(minecraft.player, body.soaked()) - Body.HARDY * body.hardyCold());
		int hottest = Math.round(Body.hottestOf(minecraft.player, body.soaked()) + Body.HARDY * body.hardyHeat());
		int felt = Math.round(body.felt());
		int x = 103;
		graphics.drawString(font, Component.translatable("livingseasons.wardrobe.good_for"), x, 18, FAINT, false);
		graphics.drawString(font, Component.translatable("livingseasons.wardrobe.range", coldest, hottest), x, 28, TEXT, false);
		graphics.drawString(font, Component.translatable("livingseasons.wardrobe.outside"), x, 42, FAINT, false);
		graphics.drawString(font, Component.translatable("livingseasons.thermometer.degrees", felt), x, 52,
				felt < coldest ? 0xFF2F6FC0 : felt > hottest ? 0xFFC0402F : TEXT, false);
		if (felt > 18) {
			boolean sunny = body.sun() > 0.15F;
			boolean below = minecraft.player.level().dimension() == Level.NETHER;
			graphics.drawString(font, Component.translatable(below ? "livingseasons.wardrobe.nether" : sunny ? "livingseasons.wardrobe.sun" : "livingseasons.wardrobe.shade"),
					x, 66, below ? 0xFFC0402F : sunny ? 0xFFB07010 : FAINT, false);
		}
		int soaked = Math.round(body.soaked() * 100.0F);
		graphics.drawString(font, soaked < 5 ? Component.translatable("livingseasons.wardrobe.dry")
				: Component.translatable("livingseasons.wardrobe.wet", soaked), x, 78, soaked < 5 ? FAINT : 0xFF2F6FC0, false);
		int usedToCold = Math.round(Body.HARDY * body.hardyCold());
		int usedToHeat = Math.round(Body.HARDY * body.hardyHeat());
		if (usedToCold > 0 || usedToHeat > 0) {
			graphics.drawString(font, Component.translatable("livingseasons.wardrobe.hardy", usedToCold, usedToHeat), x, 92, FAINT, false);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		renderTooltip(graphics, mouseX, mouseY);
	}
}
