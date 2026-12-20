package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.NetherLife;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Film sets in the Nether and the End. */
final class OtherWorldSites {
	static final BlockPos NETHER = new BlockPos(0, 64, 0);
	private static final int RADIUS = 40;
	private static final int CEILING = 42;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	private static final String[] FUNGI = {"crimson_fungus -20 -8", "crimson_fungus -28 2", "crimson_fungus -14 -22", "crimson_fungus -26 -20", "crimson_fungus -17 8",
			"warped_fungus 19 -10", "warped_fungus 27 0", "warped_fungus 15 -24", "warped_fungus 28 -18", "warped_fungus 18 9"};

	private OtherWorldSites() {
	}

	private static double height(int x, int z) {
		double hills = 2.2 * Math.sin(x * 0.16) * Math.cos(z * 0.13) + 1.2 * Math.sin(x * 0.31 + z * 0.22);
		double away = Math.sqrt(x * x + z * z * 0.8);
		// A lake of lava in the middle and cliffs all around.
		return hills + Math.min(4.0, (Math.abs(x + 0.15 * z) - 7.0) * 0.55) + Math.max(0.0, away - 30.0) * 1.5;
	}

	/** A great hall with a lake of lava, a crimson forest on the left and a warped one on the right. */
	static void buildNether(MinecraftServer server) {
		ServerLevel level = server.getLevel(Level.NETHER);
		in(server, "forceload add -48 -48 48 48");
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				int height = (int) Math.round(height(x, z));
				double roof = CEILING - Math.max(0.0, Math.sqrt(x * x + z * z) - 22.0) * 0.8 + 2.0 * Math.sin(x * 0.4) * Math.sin(z * 0.37);
				for (int y = -6; y <= CEILING + 4; y++) {
					BlockState state = y > roof ? ((x * 7 + z * 13 + y) % 41 < 3 && y < roof + 2 ? Blocks.GLOWSTONE : Blocks.NETHERRACK).defaultBlockState()
							: y > height ? (y <= 0 ? Blocks.LAVA : Blocks.AIR).defaultBlockState()
							: y == height && y > 0 ? (x < -6 ? Blocks.CRIMSON_NYLIUM : x > 6 ? Blocks.WARPED_NYLIUM : Blocks.NETHERRACK).defaultBlockState()
							: (y == height ? Blocks.SOUL_SAND : Blocks.NETHERRACK).defaultBlockState();
					level.setBlock(NETHER.offset(x, y, z), state, FLAGS);
				}
			}
		}
		in(server, "fillbiome -40 58 -40 -7 106 40 minecraft:crimson_forest");
		in(server, "fillbiome 7 58 -40 40 106 40 minecraft:warped_forest");
		in(server, "fillbiome -6 58 -40 6 106 40 minecraft:nether_wastes");
		for (String fungus : FUNGI) {
			String[] parts = fungus.split(" ");
			place(server, parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
		}
		for (int i = 0; i < 26; i++) {
			int x = 9 + i * 5 % 20;
			int z = i * 11 % 52 - 28;
			place(server, i % 2 == 0 ? "warped_forest_vegetation" : "crimson_forest_vegetation", i % 2 == 0 ? x : -x, z);
		}
	}

	private static void place(MinecraftServer server, String feature, int x, int z) {
		in(server, "place feature minecraft:%s %d %d %d".formatted(feature, x, NETHER.getY() + (int) Math.round(height(x, z)) + 1, z));
	}

	private static void in(MinecraftServer server, String command) {
		Site.command(server, "%s", "execute in minecraft:the_nether run " + command);
	}

	/** As if a storm had just passed. */
	static void scatterAsh(MinecraftServer server) {
		ServerLevel level = server.getLevel(Level.NETHER);
		for (int i = 0; i < 26000; i++) {
			NetherLife.settle(level, NETHER.offset(level.getRandom().nextInt(71) - 35, 24, level.getRandom().nextInt(71) - 35), level.getRandom());
		}
	}
}
