package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.Honey;
import io.github.yurek4308.livingseasons.Leisure;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Wild;
import io.github.yurek4308.livingseasons.WonderBlocks;
import io.github.yurek4308.livingseasons.client.TextureDetail;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;

/** Every new item of 1.8 in the inventory, at the finest texture detail. */
final class ArtScenes {
	private ArtScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("57-new-items-64", 140).at(0, 1, -30, 0.0F, 10.0F).withGui().start(ArtScenes::showNewItems).everyTick((client, step) -> {
					if (step == 1) {
						SeasonConfig.get().textureDetail = 64;
						TextureDetail.apply(client);
					}
					if (step == 100) {
						// The new things bring advancements, whose toasts would cover the picture.
						client.getToasts().clear();
						client.gui.getChat().clearMessages(false);
						client.setScreen(new InventoryScreen(client.player));
					}
				}).check(client -> {
					client.setScreen(null);
					SeasonConfig.get().textureDetail = 0;
					TextureDetail.apply(client);
				})
		);
	}

	private static void showNewItems(Stage stage) {
		stage.year(2.0F);
		stage.command("season weather clear");
		stage.command("time set 5000");
		stage.player().setGameMode(GameType.SURVIVAL);
		stage.player().getInventory().clearContent();
		List<ItemStack> things = new ArrayList<>();
		for (Honey honey : Honey.values()) {
			things.add(honey.bottle());
		}
		things.add(new ItemStack(BirchSap.SAP));
		things.add(new ItemStack(BirchSap.KVASS));
		things.add(new ItemStack(BirchSap.SAP_TAP_ITEM));
		for (Wild wild : Wild.values()) {
			things.add(new ItemStack(Forage.fruit(wild)));
		}
		things.add(new ItemStack(Forage.MUSHROOM_SKEWER));
		things.add(new ItemStack(Forage.FRIED_MUSHROOM_SKEWER));
		things.add(new ItemStack(Forage.MUSHROOM_SOUP));
		for (Item item : new Item[] {Leisure.HAMMOCK_ITEM, SeasonItems.SWIM_TRUNKS, SeasonItems.SWIMSUIT, Leisure.RUBBER_PATCH, WonderBlocks.ASH_ITEM, WonderBlocks.STAR_SHARD,
				WonderBlocks.STAR_LANTERN_ITEM, WonderBlocks.METEORIC_IRON, WonderBlocks.EMBER_STONE, WonderBlocks.BOTTLED_LIGHTNING}) {
			things.add(new ItemStack(item));
		}
		Leisure.SWIM_RINGS.forEach(ring -> things.add(new ItemStack(ring)));
		ItemStack dyed = new ItemStack(Leisure.HAMMOCK_ITEM);
		dyed.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3C8ED8, true));
		things.add(dyed);
		for (int i = 0; i < things.size() && i < 36; i++) {
			stage.player().getInventory().setItem((i + 9) % 36, things.get(i));
		}
	}
}
