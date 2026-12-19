package io.github.yurek4308.livingseasons.smoke;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Film sets: a house by a river with a farm, and a mountain slope above another house. */
final class Site {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	static final int GROUND = 62;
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
		for (int x = 9; x <= 17; x++) {
			for (int z = -8; z <= -1; z++) {
				BlockPos pos = new BlockPos(center.getX() + x, GROUND, center.getZ() + z);
				level.setBlock(pos, Blocks.FARMLAND.defaultBlockState(), FLAGS);
				level.setBlock(pos.above(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), FLAGS);
			}
		}
		int[][] trees = {{-12, 3}, {-14, 11}, {-9, 14}, {11, 9}, {16, 13}, {2, 15}, {-20, -4}, {-20, 6}, {22, 4}, {-26, 14}, {9, 18}};
		for (int i = 0; i < trees.length; i++) {
			command(server, "place feature minecraft:%s %d %d %d", KINDS[i % KINDS.length],
					center.getX() + trees[i][0], GROUND + 1, center.getZ() + trees[i][1]);
		}
		for (int i = 0; i < 160; i++) {
			BlockPos pos = new BlockPos(center.getX() + level.getRandom().nextInt(80) - 40, GROUND + 1,
					center.getZ() + level.getRandom().nextInt(80) - 40);
			if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
				level.setBlock(pos, (i % 9 == 0 ? Blocks.POPPY : Blocks.SHORT_GRASS).defaultBlockState(), FLAGS);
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
