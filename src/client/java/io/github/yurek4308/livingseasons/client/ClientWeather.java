package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** What a player sees and hears of the weather: falling leaves and blizzards. */
public final class ClientWeather {
	private static final int LEAF_TRIES = 90;
	private static final int LEAF_RADIUS = 20;
	private static final int HOWL_INTERVAL = 160;

	private static float blizzard;
	private static float previousBlizzard;

	private ClientWeather() {
	}

	static void reset() {
		blizzard = 0.0F;
		previousBlizzard = 0.0F;
	}

	/** How thick the driving snow is, 0 to 1. */
	public static float blizzard(float partialTick) {
		return Mth.lerp(partialTick, previousBlizzard, blizzard);
	}

	static void tick(Minecraft client, ClientLevel level) {
		RandomSource random = level.getRandom();
		BlockPos eye = client.gameRenderer.getMainCamera().getBlockPosition();
		boolean outside = level.getHeight(Heightmap.Types.MOTION_BLOCKING, eye.getX(), eye.getZ()) <= eye.getY() + 1;
		boolean storm = level.dimension() == Level.OVERWORLD && SeasonClock.isBlizzard()
				&& SeasonClock.isCold(level.getBiome(eye).value(), eye);

		previousBlizzard = blizzard;
		blizzard = Mth.approach(blizzard, storm ? (outside ? 1.0F : 0.35F) : 0.0F, 0.02F);
		if (storm) {
			if (outside) {
				blowSnow(level, eye, random);
			}
			if (level.getGameTime() % HOWL_INTERVAL == 0L) {
				level.playLocalSound(eye, SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER,
						outside ? 0.35F : 0.1F, 0.5F + random.nextFloat() * 0.2F, false);
			}
		}
		float year = SeasonClock.year();
		if (level.dimension() == Level.OVERWORLD && year > 2.15F && year < 3.0F) {
			dropLeaves(level, eye, random);
		}
	}

	private static void blowSnow(ClientLevel level, BlockPos eye, RandomSource random) {
		Direction wind = SeasonClock.wind();
		for (int i = 0; i < 14; i++) {
			double x = eye.getX() + (random.nextDouble() - 0.5) * 24.0 - wind.getStepX() * 5.0;
			double y = eye.getY() + (random.nextDouble() - 0.4) * 10.0;
			double z = eye.getZ() + (random.nextDouble() - 0.5) * 24.0 - wind.getStepZ() * 5.0;
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) <= y) {
				level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, wind.getStepX() * 0.7, -0.05, wind.getStepZ() * 0.7);
			}
		}
	}

	private static void dropLeaves(ClientLevel level, BlockPos eye, RandomSource random) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < LEAF_TRIES; i++) {
			pos.set(eye.getX() + random.nextInt(LEAF_RADIUS * 2 + 1) - LEAF_RADIUS,
					eye.getY() + random.nextInt(LEAF_RADIUS + 1) - LEAF_RADIUS / 4,
					eye.getZ() + random.nextInt(LEAF_RADIUS * 2 + 1) - LEAF_RADIUS);
			BlockState state = level.getBlockState(pos);
			if (SeasonBlocks.bareBranches().containsKey(state.getBlock()) && level.getBlockState(pos.move(Direction.DOWN)).isAir()) {
				level.addParticle(SeasonBlocks.LEAF_PARTICLE, pos.getX() + random.nextDouble(), pos.getY() + 0.95,
						pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0);
			}
		}
	}
}
