package io.github.yurek4308.livingseasons.smoke;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;

/** Film sets: a house by a river with a farm, and a mountain slope above another house. */
final class Site {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	static final int GROUND = 62;
	static final int LAKE_HEIGHT = 30;
	private static final String[] KINDS = {"oak", "spruce", "fancy_oak", "birch", "cherry", "oak", "spruce", "acacia"};

	private Site() {
	}

	static void buildValley(ServerLevel level, BlockPos center) {
		MinecraftServer server = level.getServer();
		command(server, "gamerule commandModificationBlockLimit 1000000");
		command(server, "forceload add %d %d %d %d", center.getX() - 48, center.getZ() - 48, center.getX() + 48, center.getZ() + 48);
		for (int x = -44; x <= 44; x++) {
			for (int z = -44; z <= 44; z++) {
				boolean river = z >= -18 && z <= -10;
				for (int y = GROUND - 5; y <= GROUND + 34; y++) {
					BlockState state = Blocks.AIR.defaultBlockState();
					if (y <= GROUND) {
						state = river && y > GROUND - 3 ? Blocks.WATER.defaultBlockState()
								: y == GROUND ? (z == -19 || z == -9 ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState()
								: Blocks.DIRT.defaultBlockState();
					}
					level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() + z), state, FLAGS);
				}
			}
		}
		command(server, "fillbiome %d %d %d %d %d %d minecraft:forest", center.getX() - 44, GROUND - 4, center.getZ() - 44,
				center.getX() + 44, GROUND + 30, center.getZ() + 44);
		command(server, "fillbiome %d %d %d %d %d %d minecraft:river", center.getX() - 44, GROUND - 4, center.getZ() - 18,
				center.getX() + 44, GROUND + 30, center.getZ() - 10);
		// The bank is broken by grass, so that the flood finds its way to the farm.
		house(level, center);
		chimney(level, center);
		pavilion(level, center.offset(-10, 0, 6));
		glassWall(level, center.offset(-22, 0, -4));
		for (int x = 9; x <= 17; x++) {
			for (int z = -8; z <= -1; z++) {
				BlockPos pos = new BlockPos(center.getX() + x, GROUND, center.getZ() + z);
				level.setBlock(pos, Blocks.FARMLAND.defaultBlockState(), FLAGS);
				level.setBlock(pos.above(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), FLAGS);
			}
		}
		int[][] trees = {{-24, 3}, {-14, 13}, {-9, 14}, {11, 9}, {16, 13}, {2, 15}, {-33, -2}, {-20, 6}, {22, 4}, {-26, 14}, {9, 18}};
		for (int i = 0; i < trees.length; i++) {
			command(server, "place feature minecraft:%s %d %d %d", KINDS[i % KINDS.length],
					center.getX() + trees[i][0], GROUND + 1, center.getZ() + trees[i][1]);
		}
		for (int i = 0; i < 160; i++) {
			BlockPos pos = new BlockPos(center.getX() + level.getRandom().nextInt(80) - 40, GROUND + 1,
					center.getZ() + level.getRandom().nextInt(80) - 40);
			if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
				if (i % 5 == 1) {
					DoublePlantBlock.placeAt(level, (i % 15 == 1 ? Blocks.ROSE_BUSH : Blocks.TALL_GRASS).defaultBlockState(), pos, FLAGS);
				} else {
					level.setBlock(pos, (i % 9 == 0 ? Blocks.POPPY : Blocks.SHORT_GRASS).defaultBlockState(), FLAGS);
				}
			}
		}
	}

	static void buildMountain(ServerLevel level, BlockPos foot) {
		command(level.getServer(), "forceload add %d %d %d %d", foot.getX() - 40, foot.getZ() - 60, foot.getX() + 40, foot.getZ() + 40);
		for (int x = -32; x <= 32; x++) {
			for (int z = -56; z <= 32; z++) {
				int height = z < 0 ? GROUND + Math.min(40, (-z * 4) / 5 + (Math.abs(x) > 24 ? (Math.abs(x) - 24) / 2 : 0)) : GROUND;
				for (int y = GROUND - 2; y <= GROUND + 48; y++) {
					BlockState state = y > height ? Blocks.AIR.defaultBlockState()
							: y == height ? (z < -14 ? Blocks.STONE : Blocks.GRASS_BLOCK).defaultBlockState()
							: Blocks.STONE.defaultBlockState();
					level.setBlock(new BlockPos(foot.getX() + x, y, foot.getZ() + z), state, FLAGS);
				}
			}
		}
		command(level.getServer(), "fillbiome %d %d %d %d %d %d minecraft:forest", foot.getX() - 32, GROUND, foot.getZ() - 56,
				foot.getX() + 32, GROUND + 48, foot.getZ() + 32);
		house(level, foot.offset(0, 0, 8));
	}

	/** Four posts and a roof with corners, which needs stairs of every shape. */
	private static void pavilion(ServerLevel level, BlockPos center) {
		for (int x : new int[] {-2, 2}) {
			for (int z : new int[] {-2, 2}) {
				for (int y = 1; y <= 3; y++) {
					level.setBlock(new BlockPos(center.getX() + x, GROUND + y, center.getZ() + z), Blocks.OAK_FENCE.defaultBlockState(), FLAGS);
				}
			}
		}
		for (int ring = 3; ring >= 1; ring--) {
			int y = GROUND + 7 - ring;
			for (int x = -ring; x <= ring; x++) {
				for (int z = -ring; z <= ring; z++) {
					if (Math.max(Math.abs(x), Math.abs(z)) != ring) {
						continue;
					}
					boolean corner = Math.abs(x) == ring && Math.abs(z) == ring;
					Direction up = Math.abs(z) == ring ? z < 0 ? Direction.SOUTH : Direction.NORTH : x < 0 ? Direction.EAST : Direction.WEST;
					StairsShape shape = !corner ? StairsShape.STRAIGHT : (x < 0) == (z < 0) ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT;
					level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() + z), Blocks.SPRUCE_STAIRS.defaultBlockState()
							.setValue(StairBlock.FACING, up).setValue(StairBlock.SHAPE, shape), FLAGS);
				}
			}
		}
		level.setBlock(new BlockPos(center.getX(), GROUND + 7, center.getZ()), Blocks.SPRUCE_SLAB.defaultBlockState(), FLAGS);
	}

	/** A stove with a brick shaft through the roof. */
	private static void chimney(ServerLevel level, BlockPos center) {
		BlockPos stove = new BlockPos(center.getX() + 3, GROUND + 1, center.getZ() + 5);
		level.setBlock(stove, Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.NORTH)
				.setValue(AbstractFurnaceBlock.LIT, true), FLAGS);
		for (int y = 1; y <= 9; y++) {
			level.setBlock(stove.above(y), Blocks.AIR.defaultBlockState(), FLAGS);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				level.setBlock(stove.above(y).relative(side), Blocks.BRICKS.defaultBlockState(), FLAGS);
			}
		}
	}

	/** A hut in the desert. */
	static void buildDesert(ServerLevel level, BlockPos center) {
		command(level.getServer(), "forceload add %d %d %d %d", center.getX() - 40, center.getZ() - 40, center.getX() + 40, center.getZ() + 40);
		for (int x = -38; x <= 38; x++) {
			for (int z = -38; z <= 38; z++) {
				int height = GROUND + (int) Math.round(1.6 + 1.6 * Math.sin(x * 0.17) * Math.cos(z * 0.13));
				for (int y = GROUND - 2; y <= GROUND + 26; y++) {
					BlockState state = y > height ? Blocks.AIR.defaultBlockState() : y < height - 2 ? Blocks.SANDSTONE.defaultBlockState()
							: Blocks.SAND.defaultBlockState();
					level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() + z), state, FLAGS);
				}
				if ((x * 31 + z * 17) % 97 == 0) {
					for (int y = 1; y <= 3; y++) {
						level.setBlock(new BlockPos(center.getX() + x, height + y, center.getZ() + z), Blocks.CACTUS.defaultBlockState(), FLAGS);
					}
				}
			}
		}
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				for (int y = 2; y <= 7; y++) {
					boolean wall = Math.abs(x) == 3 || Math.abs(z) == 3 || y == 7;
					boolean window = y == 5 && x == 0;
					level.setBlock(new BlockPos(center.getX() + x, GROUND + y, center.getZ() + z),
							(wall ? window ? Blocks.GLASS : Blocks.CUT_SANDSTONE : Blocks.AIR).defaultBlockState(), FLAGS);
				}
			}
		}
		command(level.getServer(), "fillbiome %d %d %d %d %d %d minecraft:desert", center.getX() - 38, GROUND - 2, center.getZ() - 38,
				center.getX() + 38, GROUND + 24, center.getZ() + 38);
	}

	/** Glass blocks, panes and stained glass side by side in a wooden frame. */
	private static void glassWall(ServerLevel level, BlockPos center) {
		for (int x = -5; x <= 5; x++) {
			for (int y = 1; y <= 5; y++) {
				boolean frame = y == 1 || y == 5 || x == -5 || x == -1 || x == 3 || x == 5;
				BlockState state = frame ? Blocks.SPRUCE_PLANKS.defaultBlockState()
						: x < -1 ? Blocks.GLASS.defaultBlockState()
						: x < 3 ? Blocks.GLASS_PANE.defaultBlockState().setValue(CrossCollisionBlock.EAST, true).setValue(CrossCollisionBlock.WEST, true)
						: Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
				level.setBlock(new BlockPos(center.getX() + x, GROUND + y, center.getZ()), state, FLAGS);
			}
		}
	}

	/** A lake high up in the mountains, with a gentle shore. */
	static void buildLake(ServerLevel level, BlockPos center) {
		command(level.getServer(), "forceload add %d %d %d %d", center.getX() - 32, center.getZ() - 32, center.getX() + 32, center.getZ() + 32);
		for (int x = -30; x <= 30; x++) {
			for (int z = -30; z <= 30; z++) {
				double r = Math.sqrt(x * x * 0.7 + z * z) + 1.5 * Math.sin(Math.atan2(z, x) * 3.0);
				int height = GROUND + LAKE_HEIGHT + (r < 16.0 ? 0 : (int) ((r - 16.0) / (z > 0 ? 6.0 : 2.0)));
				for (int y = GROUND; y <= GROUND + LAKE_HEIGHT + 24; y++) {
					BlockState state = y > height ? Blocks.AIR.defaultBlockState()
							: r < 10.0 && y > GROUND + LAKE_HEIGHT - 3 ? Blocks.WATER.defaultBlockState()
							: y == height ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState();
					level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() + z), state, FLAGS);
				}
			}
		}
		command(level.getServer(), "fillbiome %d %d %d %d %d %d minecraft:meadow", center.getX() - 30, GROUND, center.getZ() - 30,
				center.getX() + 30, GROUND + LAKE_HEIGHT + 20, center.getZ() + 30);
	}

	/** A small house with a steep stair roof. Its door faces north. */
	private static void house(ServerLevel level, BlockPos center) {
		for (int x = -5; x <= 5; x++) {
			for (int z = 0; z <= 6; z++) {
				boolean edge = Math.abs(x) == 5 || z == 0 || z == 6;
				for (int y = 1; y <= 4; y++) {
					BlockState state = Blocks.AIR.defaultBlockState();
					if (edge) {
						boolean window = y == 2 && z == 0 && (x == -3 || x == 3);
						boolean door = y <= 2 && z == 0 && x == 0;
						state = (door ? Blocks.AIR : window ? Blocks.GLASS : y == 1 ? Blocks.COBBLESTONE : Blocks.OAK_PLANKS).defaultBlockState();
					}
					level.setBlock(new BlockPos(center.getX() + x, GROUND + y, center.getZ() + z), state, FLAGS);
				}
			}
		}
		for (int x = -6; x <= 6; x++) {
			for (int i = 0; i < 4; i++) {
				int y = GROUND + 4 + i;
				level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() - 1 + i),
						Blocks.MANGROVE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), FLAGS);
				level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() + 7 - i),
						Blocks.MANGROVE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH), FLAGS);
				for (int z = i; Math.abs(x) == 5 && z <= 6 - i; z++) {
					level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() + z), Blocks.OAK_PLANKS.defaultBlockState(), FLAGS);
				}
			}
			level.setBlock(new BlockPos(center.getX() + x, GROUND + 8, center.getZ() + 3), Blocks.MANGROVE_SLAB.defaultBlockState(), FLAGS);
		}
	}

	static void command(MinecraftServer server, String format, Object... arguments) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
				String.format(format, arguments));
	}
}
