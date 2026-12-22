package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.GuideBook;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.client.GuideScreen;
import io.github.yurek4308.livingseasons.client.SettingsScreen;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.List;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;

/** The Book of Seasons at two sizes of the interface, the book in the hand and in the bag, and the advancements. */
final class GuideScenes {
	/** Gives the world a moment to take what the scene began with, because an open book pauses the game. */
	private static final int OPEN_AT = 6;
	private static final String[] GRANTED = {"root", "guide", "first_snow", "sled", "snowdrop", "firefly", "leaf_pile", "tea", "undersuit", "instruments"};

	private GuideScenes() {
	}

	static List<Extra> all() {
		return List.of(
				book("54-guide-front", 2, () -> GuideScreen.at("front")).start(stage -> {
					stage.year(3.45F);
					stage.command("season weather snowfall moderate 5");
				}),
				book("54-guide-sled", 2, () -> GuideScreen.at("sled")),
				book("54-guide-avalanche", 2, () -> GuideScreen.at("avalanche")),
				book("54-guide-fireflies", 2, () -> GuideScreen.at("fireflies")),
				book("54-guide-cooling", 2, () -> GuideScreen.at("nether_cooling")),
				book("54-guide-search", 2, () -> GuideScreen.searching("сніг")),
				book("54-guide-front-3", 3, () -> GuideScreen.at("front")),
				book("54-guide-contents-3", 3, () -> GuideScreen.at("contents")),
				book("54-guide-sled-3", 3, () -> GuideScreen.at("sled")),
				book("54-guide-fireflies-3", 3, () -> GuideScreen.at("fireflies")),
				book("54-guide-search-3", 3, () -> GuideScreen.searching("чай")),
				new Extra("54-guide-hand", 40).withGui().start(stage -> {
					stage.player().setGameMode(GameType.SURVIVAL);
					stage.player().getInventory().clearContent();
					stage.player().getInventory().setItem(0, new ItemStack(GuideBook.GUIDE));
					stage.player().getInventory().setItem(9, new ItemStack(GuideBook.GUIDE));
					stage.player().getInventory().selected = 0;
				}).everyTick(scaled(2, null)).check(GuideScenes::autoScale),
				new Extra("54-guide-inventory", 20).withGui().everyTick(scaled(2, () -> new InventoryScreen(Minecraft.getInstance().player))).check(GuideScenes::autoScale),
				new Extra("54-advancements", 30).withGui().start(stage -> {
					for (String name : GRANTED) {
						stage.command("advancement grant @a only livingseasons:seasons/" + name);
					}
				}).everyTick(scaled(2, GuideScenes::advancements)).check(GuideScenes::autoScale),
				new Extra("54-settings-book-button", 20).withGui().everyTick(scaled(2, () -> SettingsScreen.at(0))).check(GuideScenes::autoScale));
	}

	private static Extra book(String name, int scale, Supplier<Screen> screen) {
		return new Extra(name, 24).withGui().everyTick(scaled(scale, screen)).check(GuideScenes::autoScale);
	}

	/**
	 * Sets the size of the interface, then opens a screen once the world has caught up. The game allows no more than 2
	 * in this small window; 3 is forced to see the book even smaller than any player can make it.
	 */
	private static ObjIntConsumer<Minecraft> scaled(int scale, Supplier<Screen> screen) {
		return (client, step) -> {
			if (step == 1) {
				client.options.guiScale().set(scale);
				client.resizeDisplay();
				if (client.getWindow().getGuiScale() != scale) {
					client.getWindow().setGuiScale(scale);
				}
			}
			if (step == OPEN_AT) {
				client.getToasts().clear();
				client.gui.getChat().clearMessages(false);
				if (screen != null) {
					client.setScreen(screen.get());
				}
			}
		};
	}

	private static Screen advancements() {
		ClientAdvancements advancements = Minecraft.getInstance().getConnection().getAdvancements();
		AdvancementHolder root = advancements.get(LivingSeasons.id("seasons/root"));
		SmokeRun.problem(root == null, "the advancements of the mod did not arrive");
		advancements.setSelectedTab(root, false);
		return new AdvancementsScreen(advancements);
	}

	private static void autoScale(Minecraft client) {
		client.options.guiScale().set(0);
		client.resizeDisplay();
	}
}
