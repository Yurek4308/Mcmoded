package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.GuideBook;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** The ways into the Book of Seasons: the book in the hand, the key G, and a button beside "Done" in the settings. */
final class GuideClient {
	private static final KeyMapping OPEN = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.livingseasons.guide", GLFW.GLFW_KEY_G, "key.categories.livingseasons"));

	private GuideClient() {
	}

	static void register() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!level.isClientSide() || !stack.is(GuideBook.GUIDE)) {
				return InteractionResultHolder.pass(stack);
			}
			Minecraft.getInstance().setScreen(new GuideScreen(null));
			return InteractionResultHolder.success(stack);
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (OPEN.consumeClick()) {
				if (client.screen == null && client.player != null) {
					client.setScreen(new GuideScreen(null));
				}
			}
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof SettingsScreen)) {
				return;
			}
			for (AbstractWidget done : Screens.getButtons(screen)) {
				if (done.getMessage().equals(CommonComponents.GUI_DONE)) {
					Component name = Component.translatable("item.livingseasons.guide");
					Screens.getButtons(screen).add(new Menus.IconButton(done.getX() - 24, done.getY(), 20, 20, GuideBook.GUIDE, name,
							() -> client.setScreen(new GuideScreen(screen))));
					return;
				}
			}
		});
	}
}
