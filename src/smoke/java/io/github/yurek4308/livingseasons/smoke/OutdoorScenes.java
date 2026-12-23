package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Gear;
import io.github.yurek4308.livingseasons.HotSprings;
import io.github.yurek4308.livingseasons.Igloos;
import io.github.yurek4308.livingseasons.MeltwaterBlock;
import io.github.yurek4308.livingseasons.Orchard;
import io.github.yurek4308.livingseasons.Placer;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.WinterThings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The outdoors of 1.9: freezing rain, an igloo, a hot spring, floes, an apple tree, the halo, hoarfrost, winter coats and the new gear. */
final class OutdoorScenes {
	private OutdoorScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("59-glaze", 60).at(0, 2, -25, 180.0F, 30.0F).withShaders().start(stage -> {
					calm(stage, 2.95F, 6000);
					for (int x = -9; x <= 9; x++) {
						for (int z = -36; z <= -26; z++) {
							BlockPos pos = stage.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, stage.at(x, 0, z));
							if (stage.level().getBlockState(pos).isAir() && WinterThings.GLAZE.defaultBlockState().canSurvive(stage.level(), pos)) {
								set(stage, pos, WinterThings.GLAZE.defaultBlockState());
							}
						}
					}
				}),
				new Extra("59-igloo", 60).at(0, 8, -14, 180.0F, 28.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 6000);
					// The three designs side by side, their ways in towards the camera.
					RandomSource random = RandomSource.create(3);
					Igloos.build(placer(stage), stage.at(-9, 1, -32), Direction.SOUTH, Igloos.Design.BIG, true, random);
					Igloos.build(placer(stage), stage.at(3, 1, -31), Direction.SOUTH, Igloos.Design.WINDOWS, true, random);
					Igloos.build(placer(stage), stage.at(12, 1, -29), Direction.SOUTH, Igloos.Design.SMALL, true, random);
				}),
				new Extra("59-igloo-inside", 60).at(0, 1, -28, 180.0F, 12.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 9000);
					Igloos.build(placer(stage), stage.at(0, 1, -30), Direction.SOUTH, Igloos.Design.WINDOWS, true, RandomSource.create(5));
				}),
				new Extra("59-hot-spring", 120).at(0, 5, -18, 180.0F, 24.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 1500);
					HotSprings.terraces(placer(stage), stage.at(0, 0, -32), Direction.SOUTH, RandomSource.create(9));
				}),
				new Extra("59-hot-spring-pools", 120).at(0, 5, -21, 180.0F, 30.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 1500);
					HotSprings.build(placer(stage), stage.at(0, 0, -29), HotSprings.Kind.POOLS, RandomSource.create(11));
				}),
				new Extra("59-geyser", 80).at(0, 4, -21, 180.0F, 6.0F).withShaders().start(stage -> {
					BlockPos top = stage.at(0, 0, -30);
					calm(stage, 3.4F, 1500);
					HotSprings.build(placer(stage), top, HotSprings.Kind.GEYSER, RandomSource.create(2));
					// Time stands still in the pictures: set it to a moment when this geyser is at its height.
					stage.command("time set " + HotSprings.burstTime(top.above(2), 1500));
				}),
				new Extra("59-floes", 80).at(0, 4, -24, 0.0F, 30.0F).withShaders().start(stage -> {
					calm(stage, 0.05F, 5000);
					// The river ice in front breaks up: open water, and floes drifting on it.
					for (int x = -16; x <= 16; x++) {
						for (int z = -21; z <= -7; z++) {
							for (int y = 2; y >= -4; y--) {
								BlockPos pos = stage.at(x, y, z);
								BlockState state = stage.level().getBlockState(pos);
								if (state.is(Blocks.SNOW) && stage.level().getBlockState(pos.below()).is(SeasonBlocks.RIVER_ICE)) {
									set(stage, pos, Blocks.AIR.defaultBlockState());
								} else if (state.is(SeasonBlocks.RIVER_ICE) || state.is(Blocks.ICE)) {
									set(stage, pos, Blocks.WATER.defaultBlockState());
								}
							}
						}
					}
					int[][] floes = {{-7, -12}, {-2, -15}, {3, -11}, {7, -14}, {-11, -16}, {11, -10}};
					for (int[] at : floes) {
						BlockPos water = stage.at(at[0], 2, at[1]);
						while (water.getY() > stage.at(0, -6, 0).getY() && stage.level().getFluidState(water).isEmpty()) {
							water = water.below();
						}
						stage.command("summon livingseasons:ice_floe %d %d %d {Tags:[\"outdoor\"]}".formatted(water.getX(), water.getY() + 1, water.getZ()));
					}
				}),
				new Extra("59-orchard-blossom", 60).at(0, 3, -24, 180.0F, 12.0F).withShaders().start(stage -> {
					calm(stage, 0.86F, 6000);
					thaw(stage);
					appleTree(stage, false);
				}),
				new Extra("59-orchard-apples", 60).at(0, 3, -24, 180.0F, 12.0F).withShaders().start(stage -> {
					calm(stage, 2.1F, 6000);
					thaw(stage);
					appleTree(stage, true);
				}),
				new Extra("59-halo", 300).at(0, 2, -25, -90.0F, -20.0F).withShaders().start(stage -> calm(stage, 3.45F, 1200)),
				new Extra("59-hoarfrost", 120).at(0, 2, -25, 180.0F, 30.0F).withShaders().start(stage -> {
					calm(stage, 2.85F, 23900);
					for (int x = -6; x <= 6; x++) {
						set(stage, stage.at(x, 1, -29), Blocks.OAK_FENCE.defaultBlockState());
						set(stage, stage.at(x, 1, -33), Blocks.COBBLESTONE_WALL.defaultBlockState());
					}
				}),
				new Extra("59-winter-coats", 60).at(0, 2, -25, 180.0F, 24.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 6000);
					stage.command("tp @e[tag=snowy] 0 -200 0");
					for (int i = 0; i < 3; i++) {
						BlockPos rabbit = stage.at(-4 + i * 2, 1, -29);
						stage.command("summon minecraft:rabbit %d %d %d {Tags:[\"snowy\",\"outdoor\"],NoAI:1b,RabbitType:0,Rotation:[160f,0f]}".formatted(rabbit.getX(), rabbit.getY(), rabbit.getZ()));
						BlockPos fox = stage.at(-3 + i * 3, 1, -32);
						stage.command("summon minecraft:fox %d %d %d {Tags:[\"snowy\",\"outdoor\"],NoAI:1b,Type:\"red\",Rotation:[150f,0f]}".formatted(fox.getX(), fox.getY(), fox.getZ()));
					}
				}),
				new Extra("59-gear", 60).at(0, 2, -25, 180.0F, 14.0F).withShaders().start(stage -> {
					calm(stage, 3.3F, 6000);
					// A wall of spruce with the new things hanging on it in frames, two rows of four, and the weather vane on top of it.
					for (int x = -4; x <= 4; x++) {
						for (int y = 1; y <= 3; y++) {
							set(stage, stage.at(x, y, -31), Blocks.SPRUCE_PLANKS.defaultBlockState());
						}
					}
					String[] things = {"skates", "thermos", "ice_cream", "iced_compote", "perch", "cooked_perch", "burbot", "cooked_burbot"};
					for (int i = 0; i < things.length; i++) {
						BlockPos frame = stage.at(-3 + i % 4 * 2, 3 - i / 4, -30);
						set(stage, frame, Blocks.AIR.defaultBlockState());
						stage.command("summon minecraft:item_frame %d %d %d {Facing:3b,Fixed:1b,Tags:[\"outdoor\"],Item:{id:\"livingseasons:%s\",count:1}}"
								.formatted(frame.getX(), frame.getY(), frame.getZ(), things[i]));
					}
					set(stage, stage.at(0, 4, -31), Blocks.SPRUCE_FENCE.defaultBlockState());
					set(stage, stage.at(0, 5, -31), Gear.WEATHER_VANE.defaultBlockState());
					BlockPos foot = stage.at(-2, 1, -28);
					BlockState bag = Gear.SLEEPING_BAG.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
					set(stage, foot, bag.setValue(BedBlock.PART, BedPart.FOOT));
					set(stage, foot.north(), bag.setValue(BedBlock.PART, BedPart.HEAD));
				}),
				new Extra("59-meltwater", 60).at(0, 5, -22, 180.0F, 34.0F).withShaders().start(stage -> {
					calm(stage, 0.1F, 6000);
					// A slope of stone with snow at the top and a stream running down it.
					for (int step = 0; step < 5; step++) {
						for (int x = -2; x <= 2; x++) {
							for (int y = 1; y <= 5 - step; y++) {
								set(stage, stage.at(x, y, -34 + step), Blocks.STONE.defaultBlockState());
							}
						}
						set(stage, stage.at(0, 6 - step, -34 + step), WinterThings.MELTWATER.defaultBlockState().setValue(MeltwaterBlock.FACING, Direction.SOUTH));
					}
					for (int x = -2; x <= 2; x++) {
						set(stage, stage.at(x, 6, -35), Blocks.SNOW_BLOCK.defaultBlockState());
					}
				}));
	}

	/** What stood in the places the scenes built on, so that each scene starts from the bare valley and not among the last one's things. */
	private static final Map<BlockPos, BlockState> BEFORE = new LinkedHashMap<>();

	private static void set(Stage stage, BlockPos pos, BlockState state) {
		BEFORE.putIfAbsent(pos.immutable(), stage.level().getBlockState(pos));
		stage.level().setBlockAndUpdate(pos, state);
	}

	private static void undo(Stage stage) {
		List<Map.Entry<BlockPos, BlockState>> back = new ArrayList<>(BEFORE.entrySet());
		Collections.reverse(back);
		for (Map.Entry<BlockPos, BlockState> entry : back) {
			stage.level().setBlockAndUpdate(entry.getKey(), entry.getValue());
		}
		BEFORE.clear();
		// Down out of the world first, so that nothing vanishes in a puff in front of the camera; the herd of the snow scenes goes too.
		stage.command("tp @e[tag=outdoor] 0 -200 0");
		stage.command("tp @e[tag=snowy] 0 -200 0");
		stage.command("kill @e[tag=outdoor]");
		stage.command("kill @e[type=item]");
	}

	private static void calm(Stage stage, float year, int time) {
		undo(stage);
		stage.year(year);
		stage.command("season weather clear");
		stage.command("time set " + time);
	}

	/** Takes away the snow that earlier winter scenes left on the ground in front of the camera. */
	private static void thaw(Stage stage) {
		for (int x = -20; x <= 20; x++) {
			for (int z = -45; z <= -20; z++) {
				for (int y = 3; y >= -2; y--) {
					BlockPos pos = stage.at(x, y, z);
					if (stage.level().getBlockState(pos).is(Blocks.SNOW)) {
						set(stage, pos, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
	}

	/** Builds through set(), so that the next scene can take it all away again. */
	private static Placer placer(Stage stage) {
		return new Placer() {
			@Override
			public BlockState get(BlockPos pos) {
				return stage.level().getBlockState(pos);
			}

			@Override
			public void set(BlockPos pos, BlockState state) {
				OutdoorScenes.set(stage, pos, state);
			}
		};
	}

	/** An oak where the noise says apple trees grow, near the place the camera looks at. */
	private static void appleTree(Stage stage, boolean apples) {
		BlockPos root = stage.at(0, 1, -31);
		search:
		for (int dx = -12; dx <= 12; dx++) {
			for (int dz = -6; dz <= 2; dz++) {
				if (Orchard.isAppleTree(root.offset(dx, 4, dz))) {
					root = root.offset(dx, 0, dz);
					break search;
				}
			}
		}
		for (int y = 0; y < 4; y++) {
			set(stage, root.above(y), Blocks.OAK_LOG.defaultBlockState());
		}
		for (int x = -2; x <= 2; x++) {
			for (int y = 3; y <= 5; y++) {
				for (int z = -2; z <= 2; z++) {
					if (Math.abs(x) + Math.abs(z) + Math.max(0, y - 4) * 2 <= 3 && !(x == 0 && z == 0 && y < 4)) {
						set(stage, root.offset(x, y, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
					}
				}
			}
		}
		if (!apples) {
			return;
		}
		for (int[] at : new int[][] {{-2, 2, 0}, {1, 2, 1}, {2, 2, -1}, {0, 2, 2}, {-1, 2, -2}}) {
			set(stage, root.offset(at[0], at[1], at[2]), Orchard.HANGING_APPLE.defaultBlockState().setValue(Orchard.Hanging.RIPE, 3));
		}
		for (int[] at : new int[][] {{-3, 0, 1}, {2, 0, 2}, {1, 0, -3}}) {
			set(stage, root.offset(at[0], at[1], at[2]), Orchard.FALLEN_APPLE.defaultBlockState().setValue(Orchard.Fallen.ROT, Math.abs(at[0]) % 3));
		}
	}
}
