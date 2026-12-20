package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.Splashes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Bathing and resting. */
final class LeisureTests {
	private LeisureTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		cannonballsMakeWaves(helper, level);
	}

	/** A pool two blocks deep with a stone rim. */
	private static Vec3 pool(GameTestHelper helper) {
		SeasonTests.clear(helper, Blocks.STONE);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				boolean rim = x == 0 || z == 0 || x == 7 || z == 7;
				for (int y = 2; y <= 3; y++) {
					helper.setBlock(new BlockPos(x, y, z), rim ? Blocks.STONE : Blocks.WATER);
				}
			}
		}
		return Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 3, 3)));
	}

	private static void cannonballsMakeWaves(GameTestHelper helper, ServerLevel level) {
		Vec3 middle = pool(helper);
		double surface = Splashes.surfaceAt(level, middle.x, middle.y - 0.5, middle.z);
		helper.assertTrue(Math.abs(surface - middle.y - 0.889) < 0.01, "the water should stand at " + middle.y + " and 8/9 but stands at " + surface);
		helper.assertTrue(Double.isNaN(Splashes.surfaceAt(level, middle.x, middle.y + 3.0, middle.z)), "there is no water in the air");
		Boat boat = new Boat(level, middle.x + 2.0, surface, middle.z);
		level.addFreshEntity(boat);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		helper.assertTrue(jump(player, boat, middle, 6.0F, false) < 0.01, "an ordinary jump should not rock a boat");
		level.getServer().getPlayerList().remove(player);
		// Somebody else, because everybody rests a second between two splashes.
		player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		double pushed = jump(player, boat, middle, 6.0F, true);
		helper.assertTrue(pushed > 0.05, "a cannonball should push the boat away, but it moves by " + pushed);
		helper.assertTrue(jump(player, boat, middle, 6.0F, true) < 0.01, "who bobs up and down should splash only once");

		Body.set(player, 0.8F, 1.0F);
		Splashes.splash(level, boat, new Vec3(player.getX(), surface, player.getZ()), 1.5F, true);
		helper.assertTrue(Body.swelter(player) < 0.75F, "a wave should cool those who stand beside it");
		boat.discard();
		level.getServer().getPlayerList().remove(player);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	/** How fast the boat floats away after the player has fallen into the water. */
	private static double jump(ServerPlayer player, Boat boat, Vec3 water, float from, boolean curled) {
		boat.setDeltaMovement(Vec3.ZERO);
		player.setShiftKeyDown(false);
		player.setPos(water.add(0.0, 4.0, 0.0));
		player.doTick();
		player.setPos(water);
		player.setShiftKeyDown(curled);
		player.fallDistance = from;
		player.doTick();
		player.setShiftKeyDown(false);
		return boat.getDeltaMovement().horizontalDistance();
	}
}
