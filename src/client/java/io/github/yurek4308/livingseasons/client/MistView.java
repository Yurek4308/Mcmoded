package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.MorningMist;
import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

/** The mist of a misty morning as it looks from here: thick in valleys and over water, thin on hills, none in dry lands or frost. */
public final class MistView {
	private static final int LOOK_INTERVAL = 20;
	private static final int SAMPLES = 24;
	private static final int REACH = 28;
	/** So many blocks above the valley the mist begins to thin out, and here it ends but for a haze. */
	private static final float LOW = 4.0F;
	private static final float HIGH = 24.0F;
	private static final int PUFFS_PER_TICK = 2;

	private static float thickness;
	/** How misty this place is on a misty morning, without regard to the height of the eye. */
	private static float place;
	private static float valley;
	private static boolean looked;

	private MistView() {
	}

	static void reset() {
		thickness = 0.0F;
		looked = false;
		MorningMist.receive(0.0F, 0.0F);
		MistLights.reset();
	}

	/** How thick the mist is around the eye, 0 to 1. */
	public static float thickness() {
		return thickness;
	}

	/** How far one can see in it, in blocks. */
	static float distance() {
		return 120.0F - 92.0F * thickness;
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos eye, boolean here) {
		float now = here ? MorningMist.now() : 0.0F;
		if (now <= 0.0F && thickness <= 0.0F) {
			looked = false;
			MistLights.tick(level, eye);
			return;
		}
		if (!looked || level.getGameTime() % LOOK_INTERVAL == 0L) {
			lookAround(level, eye);
		}
		float above = (float) Mth.smoothstep(Mth.clamp((eye.getY() - valley - LOW) / (HIGH - LOW), 0.0F, 1.0F));
		thickness = Mth.approach(thickness, now * place * (1.0F - 0.8F * above), 0.008F);
		if (now * place > 0.1F) {
			puff(level, eye, level.getRandom(), now * place);
		}
		MistLights.tick(level, eye);
	}

	/** Measures the lie of the land: how deep the valley is and how much water there is. */
	private static void lookAround(ClientLevel level, BlockPos eye) {
		Holder<Biome> biome = level.getBiome(eye);
		float wet = 0.0F;
		if (biome.value().hasPrecipitation() && SeasonClock.hasSeasons(biome.value()) && !SeasonClock.isCold(biome.value(), eye)) {
			RandomSource random = level.getRandom();
			int lowest = Integer.MAX_VALUE;
			long sum = 0L;
			int water = 0;
			for (int i = 0; i < SAMPLES; i++) {
				int x = eye.getX() + random.nextInt(REACH * 2 + 1) - REACH;
				int z = eye.getZ() + random.nextInt(REACH * 2 + 1) - REACH;
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				lowest = Math.min(lowest, y);
				sum += y;
				water += level.getFluidState(new BlockPos(x, y - 1, z)).is(FluidTags.WATER) ? 1 : 0;
			}
			float floor = 0.6F * lowest + 0.4F * sum / SAMPLES;
			valley = looked ? Mth.lerp(0.2F, valley, floor) : floor;
			boolean swamp = biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP) || biome.is(BiomeTags.IS_RIVER);
			wet = Math.min(1.0F, 0.62F + (swamp ? 0.38F : 1.6F * water / SAMPLES));
		}
		place = looked ? Mth.lerp(0.15F, place, wet) : wet;
		looked = true;
	}

	/** Wisps that drift low over the ground and the water. */
	private static void puff(ClientLevel level, BlockPos eye, RandomSource random, float strength) {
		for (int i = 0; i < PUFFS_PER_TICK; i++) {
			if (random.nextFloat() > strength) {
				continue;
			}
			double angle = random.nextDouble() * Math.PI * 2.0;
			double away = 7.0 + random.nextDouble() * 38.0;
			int x = Mth.floor(eye.getX() + Math.cos(angle) * away);
			int z = Mth.floor(eye.getZ() + Math.sin(angle) * away);
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			boolean water = level.getFluidState(new BlockPos(x, y - 1, z)).is(FluidTags.WATER);
			if (y < valley + 5.0F && (water || random.nextInt(2) == 0)) {
				level.addParticle(MorningMist.PUFF, true, x + 0.5, y + 0.5 + random.nextDouble() * (water ? 0.8 : 1.8), z + 0.5, 0.0, 0.0, 0.0);
			}
		}
	}
}
