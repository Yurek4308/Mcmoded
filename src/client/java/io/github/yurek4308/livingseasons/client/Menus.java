package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.WardrobeMenu;
import io.github.yurek4308.livingseasons.WardrobeRequest;
import io.github.yurek4308.livingseasons.client.mixin.ContainerScreenAccessor;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** All the ways into the settings and the wardrobe: keys, buttons and a command. */
final class Menus {
	private static final String CATEGORY = "key.categories.livingseasons";
	private static final KeyMapping SETTINGS = KeyBindingHelper.registerKeyBinding(
			// J, not K: Iris, which most players have for shaders, turns them on and off with K.
			new KeyMapping("key.livingseasons.settings", GLFW.GLFW_KEY_J, CATEGORY));
	private static final KeyMapping WARDROBE = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.livingseasons.wardrobe", GLFW.GLFW_KEY_H, CATEGORY));

	private Menus() {
	}

	static void register() {
		MenuScreens.register(WardrobeMenu.TYPE, WardrobeScreen::new);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) ->
				dispatcher.register(ClientCommandManager.literal("livingseasons").executes(context -> {
					// The chat closes right after this, so the screen has to wait for it.
					Minecraft client = context.getSource().getClient();
					client.tell(() -> client.setScreen(new SettingsScreen(null)));
					return 1;
				})));
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof PauseScreen) {
				IconButton button = new IconButton(width - 28, 8, 20, 20, SeasonItems.SEASON_CLOCK, Component.translatable("livingseasons.settings"),
						() -> client.setScreen(new SettingsScreen(screen)));
				Screens.getButtons(screen).add(button);
			} else if (screen instanceof InventoryScreen && ClientPlayNetworking.canSend(WardrobeRequest.TYPE)) {
				IconButton button = new IconButton(0, 0, 20, 18, SeasonItems.WARM_HAT, Component.translatable("livingseasons.wardrobe"), Menus::openWardrobe);
				Screens.getButtons(screen).add(button);
				// The inventory moves aside for the recipe book.
				ScreenEvents.beforeRender(screen).register((shown, graphics, mouseX, mouseY, delta) -> follow((ContainerScreenAccessor) shown, button));
			}
		});
	}

	private static void follow(ContainerScreenAccessor inventory, Button button) {
		button.setPosition(inventory.livingseasons$left() + 126, inventory.livingseasons$top() + 61);
	}

	static void openWardrobe() {
		if (ClientPlayNetworking.canSend(WardrobeRequest.TYPE)) {
			ClientPlayNetworking.send(new WardrobeRequest());
		}
	}

	static void tick(Minecraft client) {
		while (SETTINGS.consumeClick()) {
			client.setScreen(new SettingsScreen(null));
		}
		while (WARDROBE.consumeClick()) {
			openWardrobe();
		}
	}

	/** A button with the picture of an item instead of a word. */
	static final class IconButton extends Button {
		private final ItemStack icon;

		IconButton(int x, int y, int width, int height, Item icon, Component name, Runnable action) {
			super(x, y, width, height, name, button -> action.run(), DEFAULT_NARRATION);
			this.icon = new ItemStack(icon);
			setTooltip(Tooltip.create(name));
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			super.renderWidget(graphics, mouseX, mouseY, partialTick);
			graphics.renderItem(icon, getX() + (width - 16) / 2, getY() + (height - 16) / 2);
		}

		@Override
		public void renderString(GuiGraphics graphics, Font font, int color) {
			// The picture says it all, and the tooltip says the rest.
		}
	}
}
