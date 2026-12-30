package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.ColdThings;
import io.github.yurek4308.livingseasons.FallenBranchBlock;
import io.github.yurek4308.livingseasons.FrozenFallBlock;
import io.github.yurek4308.livingseasons.FrozenFalls;
import io.github.yurek4308.livingseasons.Gales;
import io.github.yurek4308.livingseasons.IcicleBlock;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonEntities;
import io.github.yurek4308.livingseasons.SledEntity;
import io.github.yurek4308.livingseasons.WinterThings;
import io.github.yurek4308.livingseasons.Wardrobe;
import io.github.yurek4308.livingseasons.Clothes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.List;

import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.calm;
import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.set;
import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.thaw;

/** 1.10: sleet, a rink, a frozen waterfall, ice in a cave, a tree the gale felled, a village in winter, skis and a dog sled. */
final class WinterLifeScenes {
	private WinterLifeScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("60-sleet", 160).at(0, 2, -25, 180.0F, 8.0F).withShaders().start(stage -> {
					calm(stage, 2.95F, 6000);
					clearView(stage);
					stage.command("season weather sleet severe 10");
				}),
				new Extra("60-rink", 60).at(0, 4, -22, 180.0F, 28.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 6000);
					clearView(stage);
					// A rink flooded on flat ground and frozen, with a fence of spruce round it.
					for (int x = -6; x <= 6; x++) {
						for (int z = -36; z <= -27; z++) {
							boolean edge = x == -6 || x == 6 || z == -36 || z == -27;
							set(stage, stage.at(x, 1, z), edge ? Blocks.SPRUCE_FENCE.defaultBlockState() : Blocks.AIR.defaultBlockState());
							set(stage, stage.at(x, 2, z), Blocks.AIR.defaultBlockState());
							if (!edge) {
								set(stage, stage.at(x, 0, z), ColdThings.RINK_ICE.defaultBlockState());
								set(stage, stage.at(x, -1, z), Blocks.DIRT.defaultBlockState());
							}
						}
					}
					set(stage, stage.at(0, 1, -27), Blocks.AIR.defaultBlockState());
					BlockPos skater = stage.at(-2, 1, -31);
					stage.command("summon minecraft:villager %d %d %d {Tags:[\"outdoor\"],NoAI:1b,Rotation:[20f,0f]}".formatted(skater.getX(), skater.getY(), skater.getZ()));
				}),
				new Extra("60-frozen-fall", 60).at(0, 4, -22, 180.0F, 12.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 6000);
					clearView(stage);
					// A cliff with a spring at its top, the water running over the edge and spreading at its foot. Then the frost takes it,
					// all at once, as FrozenFalls does in a hard frost.
					for (int x = -5; x <= 5; x++) {
						for (int z = -38; z <= -33; z++) {
							for (int y = 0; y <= 8 - Math.abs(x) / 3; y++) {
								set(stage, stage.at(x, y, z), Blocks.STONE.defaultBlockState());
							}
						}
					}
					set(stage, stage.at(0, 8, -33), Blocks.WATER.defaultBlockState());
					set(stage, stage.at(0, 8, -32), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
					for (int y = 1; y <= 7; y++) {
						set(stage, stage.at(0, y, -32), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8));
					}
					for (int x = -3; x <= 3; x++) {
						for (int z = -32; z <= -28; z++) {
							int far = Math.abs(x) + Math.abs(z + 32);
							if (far > 0 && far <= 4) {
								set(stage, stage.at(x, 1, z), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, far));
							}
						}
					}
					FrozenFalls.freeze(stage.level(), stage.at(0, 4, -32));
				}),
				new Extra("60-cave-ice", 60).at(0, 2, -25, 180.0F, 6.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 6000);
					clearView(stage);
					// A hill of stone with the mouth of a cave towards the camera: icicles hang from its roof, glaze lies on its floor, and its
					// pool has frozen.
					for (int x = -7; x <= 7; x++) {
						for (int z = -44; z <= -31; z++) {
							int high = 8 - Math.max(0, Math.abs(x) - 4);
							for (int y = 0; y <= high; y++) {
								boolean cave = z >= -42 && Math.abs(x) <= 2 && y >= 1 && y <= 4 && !(Math.abs(x) == 2 && y == 4);
								set(stage, stage.at(x, y, z), cave ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState());
							}
						}
					}
					RandomSource random = RandomSource.create(7);
					for (int x = -1; x <= 1; x++) {
						for (int z = -40; z <= -32; z++) {
							if (random.nextInt(3) != 0) {
								int length = 1 + random.nextInt(3);
								set(stage, stage.at(x, 4, z), SeasonBlocks.ICICLE.defaultBlockState().setValue(IcicleBlock.LENGTH, length));
							}
						}
					}
					for (int x = -2; x <= 2; x++) {
						for (int z = -40; z <= -32; z++) {
							if (z <= -37 && Math.abs(x) <= 1) {
								set(stage, stage.at(x, 0, z), SeasonBlocks.RIVER_ICE.defaultBlockState());
							} else if (random.nextInt(2) == 0) {
								set(stage, stage.at(x, 1, z), WinterThings.GLAZE.defaultBlockState());
							}
						}
					}
				}),
				new Extra("60-gale", 60).at(0, 3, -21, 180.0F, 12.0F).withShaders().start(stage -> {
					calm(stage, 2.6F, 6000);
					thaw(stage);
					clearView(stage);
					stage.command("season weather thunderstorm severe 10");
					stage.command("season wind east 100");
					// Two old birches that grew by themselves: the gale fells the one, and breaks branches off the other.
					BlockPos felled = stage.at(-5, 1, -31);
					tree(stage, felled, 8);
					tree(stage, stage.at(9, 1, -37), 7);
					Gales.fell(stage.level(), felled, RandomSource.create(4));
					int[][] branches = {{-3, -26, 0}, {2, -25, 1}, {5, -27, 3}, {8, -32, 2}};
					for (int[] at : branches) {
						BlockPos ground = stage.at(at[0], 1, at[1]);
						if (stage.level().getBlockState(ground).canBeReplaced()) {
							set(stage, ground, ColdThings.FALLEN_BRANCH.defaultBlockState().setValue(FallenBranchBlock.FACING, Direction.from2DDataValue(at[2])));
						}
					}
				}),
				new Extra("60-village-winter", 220).at(-4, 3, -15, 200.0F, 4.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 1500);
					clearView(stage);
					house(stage, stage.at(0, 1, -32));
					int[][] places = {{-4, -25}, {-1, -26}, {8, -25}, {9, -28}};
					for (int i = 0; i < 4; i++) {
						BlockPos at = stage.at(places[i][0], 1, places[i][1]);
						stage.command("summon minecraft:villager %d %d %d {Tags:[\"outdoor\"],NoAI:1b,Rotation:[%df,0f],VillagerData:{type:\"minecraft:snow\",profession:\"minecraft:%s\",level:1}}"
								.formatted(at.getX(), at.getY(), at.getZ(), 170 + i * 10, new String[] {"farmer", "none", "shepherd", "fletcher"}[i]));
					}
				}).check(client -> io.github.yurek4308.livingseasons.LivingSeasons.LOGGER.info("SMOKE chimneys {}",
						io.github.yurek4308.livingseasons.client.ClientWeather.chimneys())),
				new Extra("60-villagers-frost", 60).at(0, 2, -24, 180.0F, 10.0F).withShaders().start(stage -> {
					calm(stage, 3.5F, 1000);
					clearView(stage);
					villagers(stage);
				}),
				new Extra("60-villagers-summer", 60).at(0, 2, -24, 180.0F, 10.0F).withShaders().start(stage -> {
					calm(stage, 1.5F, 6000);
					thaw(stage);
					clearView(stage);
					villagers(stage);
				}),
				new Extra("60-skis", 60).at(0, 1, -28, 160.0F, -18.0F).posing().start(stage -> {
					calm(stage, 3.4F, 6000);
					clearView(stage);
					stage.player().setGameMode(GameType.SURVIVAL);
					Wardrobe.wear(stage.player(), Clothes.BOOTS, new ItemStack(ColdThings.SKIS));
				}).everyTick((client, step) -> {
					// The body turned away from the camera, so that the skis show from the side and not end on.
					if (client.player != null) {
						float body = client.player.getYRot() + 50.0F;
						client.player.yBodyRot = body;
						client.player.yBodyRotO = body;
					}
				}).check(client -> io.github.yurek4308.livingseasons.LivingSeasons.LOGGER.info("SMOKE skis: speed {} on snow, worn {}",
						client.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED),
						io.github.yurek4308.livingseasons.Skis.wears(client.player))),
				new Extra("60-dog-team", 80).at(1, 3, -24, 180.0F, 22.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 6000);
					clearView(stage);
					// Flat snow to stand on, the sled facing east and four wolves in harness in front of it.
					for (int x = -5; x <= 7; x++) {
						for (int z = -33; z <= -27; z++) {
							set(stage, stage.at(x, 0, z), Blocks.SNOW_BLOCK.defaultBlockState());
							set(stage, stage.at(x, 1, z), Blocks.AIR.defaultBlockState());
							set(stage, stage.at(x, 2, z), Blocks.AIR.defaultBlockState());
						}
					}
					BlockPos at = stage.at(-2, 1, -30);
					SledEntity sled = SeasonEntities.SLED.create(stage.level());
					sled.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90.0F, 0.0F);
					sled.addTag("outdoor");
					stage.level().addFreshEntity(sled);
					for (int i = 0; i < 4; i++) {
						Wolf wolf = EntityType.WOLF.create(stage.level());
						wolf.moveTo(at.getX() + 2.5 + i, at.getY(), at.getZ() + 0.5, -90.0F, 0.0F);
						wolf.tame(stage.player());
						wolf.setNoAi(true);
						wolf.addTag("outdoor");
						stage.level().addFreshEntity(wolf);
						sled.harness(wolf);
					}
				}).check(client -> client.level.entitiesForRendering().forEach(entity -> {
					if (entity instanceof SledEntity sled) {
						io.github.yurek4308.livingseasons.LivingSeasons.LOGGER.info("SMOKE sled at {} with {} dogs", sled.blockPosition(), sled.dogs());
					}
				})),
				new Extra("61-ice-fishing", 80).at(0, 1, -23, 0.0F, 38.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 6000);
					// A frozen pond with a hole cut in it, and a line cast into the hole.
					for (int x = -5; x <= 5; x++) {
						for (int z = -27; z <= -15; z++) {
							set(stage, stage.at(x, -2, z), Blocks.DIRT.defaultBlockState());
							set(stage, stage.at(x, -1, z), Blocks.WATER.defaultBlockState());
							set(stage, stage.at(x, 0, z), SeasonBlocks.RIVER_ICE.defaultBlockState());
							for (int y = 1; y <= 3; y++) {
								set(stage, stage.at(x, y, z), Blocks.AIR.defaultBlockState());
							}
						}
					}
					BlockPos hole = stage.at(0, 0, -21);
					set(stage, hole, Blocks.WATER.defaultBlockState());
					stage.player().setGameMode(GameType.SURVIVAL);
					stage.player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.FISHING_ROD));
				}).everyTick((client, step) -> {
					// Once the player stands in place, the line goes into the hole.
					if (step == 10) {
						net.minecraft.server.level.ServerPlayer player = client.getSingleplayerServer().getPlayerList().getPlayers().get(0);
						client.getSingleplayerServer().execute(() -> {
							if (player.fishing == null) {
								player.getMainHandItem().use(player.level(), player, net.minecraft.world.InteractionHand.MAIN_HAND);
							}
							if (player.fishing != null) {
								BlockPos hole = BlockPos.containing(player.getX(), player.getY() - 1.0, player.getZ() + 2.0);
								player.fishing.moveTo(hole.getX() + 0.5, hole.getY() + 0.75, hole.getZ() + 0.5);
								player.fishing.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
							}
						});
					}
				}).check(client -> {
					net.minecraft.server.level.ServerPlayer player = client.getSingleplayerServer().getPlayerList().getPlayers().get(0);
					BlockPos hole = BlockPos.containing(player.getX(), player.getY() - 1.0, player.getZ() + 2.0);
					io.github.yurek4308.livingseasons.LivingSeasons.LOGGER.info("SMOKE ice hole: {} with ice round it {}, hook {}", player.level().getBlockState(hole),
							io.github.yurek4308.livingseasons.IceFishing.isHole((net.minecraft.server.level.ServerLevel) player.level(), hole),
							player.fishing == null ? "none" : player.fishing.blockPosition() + (player.fishing.isInWater() ? " in water" : " not in water"));
				}),
				new Extra("62-fishing-net", 60).at(0, 2, -23, 0.0F, 28.0F).withShaders().start(stage -> {
					calm(stage, 1.5F, 23500);
					thaw(stage);
					// A pond at dawn with three nets in it: an empty one, one with a fish, and a full one.
					for (int x = -4; x <= 4; x++) {
						for (int z = -21; z <= -15; z++) {
							set(stage, stage.at(x, -1, z), Blocks.DIRT.defaultBlockState());
							set(stage, stage.at(x, 0, z), Blocks.WATER.defaultBlockState());
							for (int y = 1; y <= 3; y++) {
								set(stage, stage.at(x, y, z), Blocks.AIR.defaultBlockState());
							}
						}
					}
					for (int i = 0; i < 3; i++) {
						set(stage, stage.at(-2 + i * 2, 0, -19), ColdThings.FISHING_NET.defaultBlockState()
								.setValue(io.github.yurek4308.livingseasons.FishingNetBlock.CATCH, i == 0 ? 0 : i == 1 ? 1 : 3));
					}
				}),
				new Extra("62-warm-room", 60).at(0, 2, -28, 0.0F, 5.0F).start(stage -> {
					calm(stage, 3.45F, 6000);
					// A closed room of stone, five by five by three inside, with a campfire in a corner and the camera in the other.
					for (int x = -3; x <= 3; x++) {
						for (int z = -30; z <= -24; z++) {
							for (int y = 0; y <= 4; y++) {
								boolean wall = x == -3 || x == 3 || z == -30 || z == -24 || y == 0 || y == 4;
								set(stage, stage.at(x, y, z), wall ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
							}
						}
					}
					set(stage, stage.at(2, 1, -25), Blocks.CAMPFIRE.defaultBlockState());
					set(stage, stage.at(0, 2, -24), Blocks.GLASS.defaultBlockState());
				}).check(client -> {
					net.minecraft.server.level.ServerLevel server = client.getSingleplayerServer().overworld();
					BlockPos far = BlockPos.containing(client.player.getX(), client.player.getY() + 1.0, client.player.getZ());
					io.github.yurek4308.livingseasons.LivingSeasons.LOGGER.info("SMOKE warm room: {} degrees by the window far from the fire, {} outside, {} on the client",
							client.getSingleplayerServer().submit(() -> io.github.yurek4308.livingseasons.Climate.temperature(server, far)).join(),
							client.getSingleplayerServer().submit(() -> io.github.yurek4308.livingseasons.Climate.outdoorTemperature(server, far)).join(),
							io.github.yurek4308.livingseasons.Climate.temperature(client.level, far));
				}));
	}

	/** Takes the flowers and grass out of the way between the camera and what it looks at. */
	private static void clearView(Stage stage) {
		for (int x = -7; x <= 7; x++) {
			for (int z = -33; z <= -20; z++) {
				for (int y = 2; y >= 1; y--) {
					BlockPos pos = stage.at(x, y, z);
					if (stage.level().getBlockState(pos).getBlock() instanceof BushBlock) {
						set(stage, pos, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		// The pigs of the valley wander off somewhere else for the picture.
		BlockPos here = stage.at(0, 1, -27);
		BlockPos away = stage.at(70, 6, -27);
		stage.command("execute positioned %d %d %d run tp @e[type=minecraft:pig,distance=..36] %d %d %d".formatted(here.getX(), here.getY(), here.getZ(),
				away.getX(), away.getY(), away.getZ()));
	}

	/** A birch of this many logs with a crown of leaves that grew by themselves. */
	private static void tree(Stage stage, BlockPos root, int high) {
		set(stage, root.below(), Blocks.GRASS_BLOCK.defaultBlockState());
		for (int y = 0; y < high; y++) {
			set(stage, root.above(y), Blocks.BIRCH_LOG.defaultBlockState());
		}
		for (int x = -2; x <= 2; x++) {
			for (int y = high - 3; y <= high; y++) {
				for (int z = -2; z <= 2; z++) {
					int spread = y >= high - 1 ? 1 : 2;
					if (Math.abs(x) <= spread && Math.abs(z) <= spread && !(x == 0 && z == 0 && y < high) && !(Math.abs(x) == 2 && Math.abs(z) == 2)) {
						set(stage, root.offset(x, y, z), Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
					}
				}
			}
		}
	}

	/** A cottage of logs and planks with a bed inside, firewood stacked against its wall, and a path swept to its door. */
	private static void house(Stage stage, BlockPos corner) {
		for (int x = 0; x <= 6; x++) {
			for (int z = 0; z <= 5; z++) {
				for (int y = 0; y <= 3; y++) {
					boolean wall = x == 0 || x == 6 || z == 0 || z == 5;
					boolean post = (x == 0 || x == 6) && (z == 0 || z == 5);
					BlockState state = !wall ? Blocks.AIR.defaultBlockState() : post ? Blocks.SPRUCE_LOG.defaultBlockState()
							: y == 1 && (x == 2 || x == 4) && z == 5 ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState();
					set(stage, corner.offset(x, y, z), state);
				}
				set(stage, corner.offset(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
				set(stage, corner.offset(x, 4, z), Blocks.SPRUCE_SLAB.defaultBlockState());
			}
		}
		set(stage, corner.offset(3, 0, 5), Blocks.AIR.defaultBlockState());
		set(stage, corner.offset(3, 1, 5), Blocks.AIR.defaultBlockState());
		BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
		set(stage, corner.offset(1, 0, 3), bed.setValue(BedBlock.PART, BedPart.FOOT));
		set(stage, corner.offset(1, 0, 2), bed.setValue(BedBlock.PART, BedPart.HEAD));
		// Firewood against the wall beside the door, ends out.
		for (int x = 4; x <= 5; x++) {
			for (int y = 0; y <= 1; y++) {
				set(stage, corner.offset(x, y, 6), Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
			}
		}
		// The path to the door, swept clean of snow.
		for (int z = 6; z <= 12; z++) {
			set(stage, corner.offset(3, 0, z), Blocks.AIR.defaultBlockState());
			set(stage, corner.offset(3, -1, z), Blocks.DIRT_PATH.defaultBlockState());
		}
	}

	/** Five villagers in a row, each with their own taste in clothes. */
	private static void villagers(Stage stage) {
		String[] trades = {"farmer", "librarian", "shepherd", "fisherman", "none"};
		for (int i = 0; i < trades.length; i++) {
			BlockPos at = stage.at(-4 + i * 2, 1, -29 - i % 2);
			stage.command("summon minecraft:villager %d %d %d {Tags:[\"outdoor\"],NoAI:1b,Rotation:[%df,0f],VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:%s\",level:1}}"
					.formatted(at.getX(), at.getY(), at.getZ(), i * 8 - 16, trades[i]));
		}
	}
}
