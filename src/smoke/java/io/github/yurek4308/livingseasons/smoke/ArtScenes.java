package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.BerryBushBlock;
import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.GrowsWild;
import io.github.yurek4308.livingseasons.Honey;
import io.github.yurek4308.livingseasons.Leisure;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.NatureData;
import io.github.yurek4308.livingseasons.SapTapBlock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Wild;
import io.github.yurek4308.livingseasons.WildMushroomBlock;
import io.github.yurek4308.livingseasons.WonderBlocks;
import io.github.yurek4308.livingseasons.client.TextureDetail;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** Birch sap, mushrooms and berries, morning mist and honey. */
final class ArtScenes {
	private ArtScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("50-sap-tap", 120).at(31, 1, -3, 18.0F, 8.0F).start(ArtScenes::tapBirch),
				new Extra("50-mushrooms", 60).at(32, 1, 24, 0.0F, 36.0F).start(ArtScenes::lineUpMushrooms),
				new Extra("50-berries", 60).at(32, 1, 23, -6.0F, 27.0F).start(ArtScenes::lineUpBerries),
				new Extra("50-basket", 60).at(0, 1, -30, 0.0F, 10.0F).withGui().start(ArtScenes::fillBasket).everyTick((client, step) -> {
					if (step == 20) {
						client.setScreen(new InventoryScreen(client.player));
					}
				}).check(client -> client.setScreen(null)),
				new Extra("57-new-items-64", 140).at(0, 1, -30, 0.0F, 10.0F).withGui().start(ArtScenes::showNewItems).everyTick((client, step) -> {
					if (step == 1) {
						SeasonConfig.get().textureDetail = 64;
						TextureDetail.apply(client);
					}
					if (step == 100) {
						client.setScreen(new InventoryScreen(client.player));
					}
				}).check(client -> {
					client.setScreen(null);
					SeasonConfig.get().textureDetail = 0;
					TextureDetail.apply(client);
				}),
				new Extra("50-wood-birch", 160).at(-28, 1, 24, 10.0F, 24.0F).start(stage -> wood(stage, "birch_forest", "birch", 2.0F)),
				new Extra("50-wood-taiga", 160).at(-28, 1, 24, 10.0F, 24.0F).start(stage -> wood(stage, "taiga", "spruce", 1.6F)),
				new Extra("50-mist", 260).at(5, 2, -29, 8.0F, 4.0F).withShaders().start(stage -> misty(stage, 23150)),
				new Extra("50-mist-dark", 220).at(-9, 1, -24, -28.0F, 2.0F).withShaders().start(stage -> misty(stage, 22300)),
				new Extra("50-mist-hill", 220).at(10, 19, -40, 14.0F, 22.0F).withShaders().start(stage -> misty(stage, 23300)),
				new Extra("50-clear", 200).at(5, 2, -29, 8.0F, 4.0F).withShaders().start(stage -> {
					calm(stage, 2.4F, 23150);
					stage.command("season mist off");
				}));
	}

	private static void calm(Stage stage, float year, int time) {
		stage.year(year);
		stage.command("season weather clear");
		stage.command("time set " + time);
	}

	private static void set(Stage stage, int x, int y, int z, BlockState state) {
		stage.level().setBlock(stage.at(x, y, z), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	private static void tapBirch(Stage stage) {
		calm(stage, 0.5F, 4000);
		for (int y = 1; y <= 7; y++) {
			set(stage, 30, y, 0, Blocks.BIRCH_LOG.defaultBlockState());
			for (int x = -2; y >= 5 && x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					if (x != 0 || z != 0) {
						set(stage, 30 + x, y, z, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 2));
					}
				}
			}
		}
		set(stage, 30, 2, -1, BirchSap.SAP_TAP.defaultBlockState().setValue(SapTapBlock.LEVEL, 3).setValue(SapTapBlock.DRIPPING, true));
		set(stage, 31, 2, 0, BirchSap.SAP_TAP.defaultBlockState().setValue(SapTapBlock.FACING, Direction.EAST));
	}

	/** The house by the river on a misty morning, with lamps, fires and lit windows. */
	private static void misty(Stage stage, int time) {
		calm(stage, 2.4F, time);
		int[][] posts = {{-4, -7}, {5, -7}, {-14, -7}, {14, -20}, {-16, -21}, {20, -8}, {-3, -21}};
		for (int[] post : posts) {
			set(stage, post[0], 1, post[1], Blocks.SPRUCE_FENCE.defaultBlockState());
			set(stage, post[0], 2, post[1], Blocks.LANTERN.defaultBlockState());
		}
		set(stage, -8, 1, -5, Blocks.CAMPFIRE.defaultBlockState());
		set(stage, 10, 1, -20, Blocks.SOUL_LANTERN.defaultBlockState());
		set(stage, -2, 3, -1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
		for (int x = -3; x <= 3; x += 3) {
			stage.level().setBlockAndUpdate(stage.at(x, 1, 2), Blocks.LANTERN.defaultBlockState());
		}
		stage.command("season mist");
	}

	private static void lawn(Stage stage) {
		stage.command("season wind east 0");
		for (int x = 24; x <= 40; x++) {
			for (int z = 20; z <= 32; z++) {
				set(stage, x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
				set(stage, x, 1, z, Blocks.AIR.defaultBlockState());
				set(stage, x, 2, z, Blocks.AIR.defaultBlockState());
			}
		}
	}

	/** Honey, sap and everything from the woods, as it looks in the inventory. */
	private static void fillBasket(Stage stage) {
		calm(stage, 2.0F, 5000);
		stage.player().setGameMode(GameType.SURVIVAL);
		stage.player().getInventory().clearContent();
		List<ItemStack> things = new ArrayList<>(List.of(new ItemStack(Items.HONEY_BOTTLE)));
		for (Honey honey : Honey.values()) {
			things.add(honey.bottle());
		}
		things.add(new ItemStack(BirchSap.SAP, 4));
		things.add(new ItemStack(BirchSap.KVASS, 3));
		things.add(new ItemStack(BirchSap.SAP_TAP_ITEM));
		for (Wild wild : Wild.values()) {
			things.add(new ItemStack(Forage.fruit(wild), 5));
		}
		for (Wild wild : Wild.values()) {
			if (wild.berries) {
				things.add(new ItemStack(Forage.plant(wild)));
			}
		}
		things.add(new ItemStack(Forage.MUSHROOM_SKEWER));
		things.add(new ItemStack(Forage.FRIED_MUSHROOM_SKEWER));
		things.add(new ItemStack(Forage.MUSHROOM_SOUP));
		things.forEach(stage.player().getInventory()::add);
	}

	/** Every item of 1.8 at once, to see their fine textures side by side. */
	private static void showNewItems(Stage stage) {
		calm(stage, 2.0F, 5000);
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

	private static void lineUpMushrooms(Stage stage) {
		calm(stage, 2.0F, 5000);
		lawn(stage);
		Wild[] kinds = {Wild.PORCINI, Wild.CHANTERELLE, Wild.BIRCH_BOLETE, Wild.RUSSULA, Wild.DEATH_CAP};
		for (int i = 0; i < kinds.length; i++) {
			for (int row = 0; row < 3; row++) {
				set(stage, 34 - i, 1, 26 + row, Forage.plant(kinds[i]).defaultBlockState().setValue(WildMushroomBlock.AGE, row == 0 ? 1 : 2 - row));
			}
		}
	}

	private static void lineUpBerries(Stage stage) {
		calm(stage, 1.5F, 5000);
		lawn(stage);
		Wild[] kinds = {Wild.WILD_STRAWBERRY, Wild.BLUEBERRY, Wild.RASPBERRY, Wild.BLACKBERRY};
		for (int i = 0; i < kinds.length; i++) {
			for (int row = 0; row < 3; row++) {
				set(stage, 34 - i, 1, 26 + row, Forage.plant(kinds[i]).defaultBlockState().setValue(BerryBushBlock.AGE, BerryBushBlock.RIPE - row));
			}
		}
	}

	/** A small wood, with whatever comes up there by itself after a few rains. */
	private static void wood(Stage stage, String biome, String tree, float year) {
		calm(stage, year, 4000);
		BlockPos corner = stage.at(-42, 0, 22);
		BlockPos end = stage.at(-12, 30, 42);
		stage.command("fill %d %d %d %d %d %d air".formatted(corner.getX(), corner.getY() + 1, corner.getZ(), end.getX(), end.getY(), end.getZ()));
		stage.command("fillbiome %d %d %d %d %d %d minecraft:%s".formatted(corner.getX(), corner.getY() - 4, corner.getZ(), end.getX(), end.getY(), end.getZ(), biome));
		for (int i = 0; i < 12; i++) {
			BlockPos at = stage.at(-39 + i % 4 * 8 + i / 4 * 2, 1, 28 + i / 4 * 5 + i % 2);
			stage.command("place feature minecraft:%s %d %d %d".formatted(tree, at.getX(), at.getY(), at.getZ()));
		}
		NatureData data = NatureData.get(stage.level());
		int found = 0;
		for (int rain = 0; rain < 1; rain++) {
			data.setRain(30000L, rain);
			for (int x = -41; x <= -13; x++) {
				for (int z = 23; z <= 41; z++) {
					BlockPos pos = stage.at(x, 1, z);
					BlockPos floor = pos.atY(stage.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()));
					for (int i = 0; i < 60; i++) {
						found += Forage.tickColumn(stage.level(), floor, stage.level().getBiome(floor), stage.level().getRandom());
					}
					BlockState state = stage.level().getBlockState(floor);
					if (state.hasProperty(GrowsWild.WILD) && state.getBlock() instanceof BerryBushBlock) {
						stage.level().setBlockAndUpdate(floor, state.setValue(BerryBushBlock.AGE, BerryBushBlock.RIPE));
					}
				}
			}
		}
		LivingSeasons.LOGGER.info("SMOKE wood {}: {} mushrooms and berries on 551 blocks after a rain", biome, found);
		SmokeRun.problem(found < 4, "hardly anything came up in the " + biome + ": " + found);
	}
}
