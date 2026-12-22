package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Ground;
import io.github.yurek4308.livingseasons.Phase;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

/** Small things that tell what time of the season it is: petals, fluff, gossamer, dripping roofs and hoarfrost. */
final class PhaseDetails {
	private static final int REACH = 22;
	private static final int HOAR_STEPS = 5;

	/** Hoarfrost on the grass, 0 to 1. It grows before dawn and is gone by noon. */
	private static float hoar;

	private PhaseDetails() {
	}

	static void reset() {
		hoar = 0.0F;
	}

	/** How white the frost is right now, without steps, for what is drawn every frame. */
	static float hoarNow() {
		return hoar;
	}

	/** In steps, because every step draws the land again. */
	static float hoar() {
		return Math.round(hoar * HOAR_STEPS) / (float) HOAR_STEPS;
	}

	static void tick(ClientLevel level, BlockPos eye) {
		Phase phase = SeasonClock.phase();
		RandomSource random = level.getRandom();
		int time = (int) (level.getDayTime() % 24000L);
		boolean day = time > 500 && time < 12000;
		boolean dry = !SeasonClock.weather().wet;
		// Any clear night with frost leaves hoarfrost, most of all in the weeks between autumn and winter. It goes when the sun has risen,
		// later under a grey sky.
		boolean season = phase == Phase.FIRST_FROSTS || phase == Phase.FIRST_THAW || phase == Phase.EARLY_WINTER;
		boolean cold = Climate.outdoorTemperature(level, eye) < 1.5F && SeasonClock.cloudiness() < 0.75F;
		boolean grey = SeasonClock.cloudiness() > 0.6F;
		int melts = grey ? 4200 : 2600;
		boolean frosty = (season || cold) && dry && (time > 20500 || time < melts);
		float wanted = !frosty ? 0.0F : time > 20500 ? (time - 20500) / 2500.0F : 1.0F - Math.max(0, time - (grey ? 2000 : 900)) / (float) (melts - (grey ? 2000 : 900));
		hoar = Mth.approach(hoar, Mth.clamp(wanted, 0.0F, 1.0F), 0.01F);
		switch (phase) {
			case BLOSSOM -> {
				if (day && dry) {
					fromTrees(level, eye, random, SeasonBlocks.PETAL_PARTICLE, 16);
				}
			}
			case EARLY_SUMMER -> {
				if (day && dry) {
					inTheAir(level, eye, random, SeasonBlocks.FLUFF_PARTICLE, 2);
				}
			}
			case INDIAN_SUMMER -> {
				if (day && dry && random.nextInt(3) == 0) {
					inTheAir(level, eye, random, SeasonBlocks.GOSSAMER_PARTICLE, 1);
				}
			}
			case FIRST_THAW, WINTER_THAW -> drip(level, eye, random);
			default -> { }
		}
	}

	private static void fromTrees(ClientLevel level, BlockPos eye, RandomSource random, SimpleParticleType particle, int tries) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < tries; i++) {
			pos.set(eye.getX() + random.nextInt(REACH * 2 + 1) - REACH, eye.getY() + random.nextInt(18) - 4, eye.getZ() + random.nextInt(REACH * 2 + 1) - REACH);
			if (BareTrees.sheds(level.getBlockState(pos).getBlock()) && level.getBlockState(pos.below()).isAir()) {
				level.addParticle(particle, pos.getX() + random.nextDouble(), pos.getY() - 0.1, pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0);
			}
		}
	}

	private static void inTheAir(ClientLevel level, BlockPos eye, RandomSource random, SimpleParticleType particle, int count) {
		for (int i = 0; i < count; i++) {
			int x = eye.getX() + random.nextInt(REACH * 2 + 1) - REACH;
			int z = eye.getZ() + random.nextInt(REACH * 2 + 1) - REACH;
			int ground = Ground.height(level, x, z);
			double y = Math.max(ground, eye.getY() - 4) + 0.5 + random.nextDouble() * 9.0;
			if (Math.abs(ground - eye.getY()) < 24 && level.getBiome(new BlockPos(x, ground, z)).value().getBaseTemperature() < 0.95F) {
				level.addParticle(particle, x + random.nextDouble(), y, z + random.nextDouble(), 0.0, 0.0, 0.0);
			}
		}
	}

	/** Melting snow drips from roofs and branches. */
	private static void drip(ClientLevel level, BlockPos eye, RandomSource random) {
		for (int i = 0; i < 24; i++) {
			int x = eye.getX() + random.nextInt(REACH * 2 + 1) - REACH;
			int z = eye.getZ() + random.nextInt(REACH * 2 + 1) - REACH;
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
			if (!Snow.isSnow(level.getBlockState(top)) || SeasonClock.isCold(level.getBiome(top).value(), top)) {
				continue;
			}
			// Only where the snow lies on something with air below: eaves, branches, bridges.
			BlockPos edge = top.below();
			while (top.getY() - edge.getY() < 3 && !level.getBlockState(edge).isAir()) {
				edge = edge.below();
			}
			if (level.getBlockState(edge).isAir()) {
				double px = x + random.nextDouble();
				double pz = z + random.nextDouble();
				level.addParticle(ParticleTypes.FALLING_WATER, px, edge.getY() + 0.95, pz, 0.0, 0.0, 0.0);
				if (random.nextInt(6) == 0) {
					level.playLocalSound(px, edge.getY(), pz, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.WEATHER, 0.35F,
							0.9F + random.nextFloat() * 0.4F, false);
				}
			}
		}
	}

	static boolean hasShootingStars() {
		return SeasonClock.isRunning() && SeasonClock.phase() == Phase.LATE_SUMMER && !SeasonClock.weather().wet && SeasonClock.weather() != Weather.FOG;
	}
}
