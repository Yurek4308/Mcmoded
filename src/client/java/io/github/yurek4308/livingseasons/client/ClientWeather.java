package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.Sandstorm;
import io.github.yurek4308.livingseasons.MoreParticles;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** What a player sees and hears of the weather: falling leaves, hail, mist and storms. */
public final class ClientWeather {
	private static final int LEAF_TRIES = 90;
	private static final int LEAF_RADIUS = 20;

	private static float fog;
	private static float previousFog;
	private static float fogDistance = 60.0F;
	private static float sandiness;

	private ClientWeather() {
	}

	static void reset() {
		fog = 0.0F;
		previousFog = 0.0F;
		AmbientSounds.reset();
		WindowPanes.reset();
		CanvasView.reset();
		Footprints.reset();
		SnowCover.reset();
		BodyHud.reset();
		Breath.reset();
		PhaseDetails.reset();
		SummerLife.reset();
		Clouds.reset();
		sandiness = 0.0F;
		MistView.reset();
		SkyRenderer.reset();
	}

	/** How far the weather has closed in on the view, 0 to 1. */
	public static float fog(float partialTick) {
		return Mth.lerp(partialTick, previousFog, fog);
	}

	/** How many houses near the villagers around here smoke from their roofs. */
	public static int chimneys() {
		return Outdoors.chimneys();
	}

	/** How many footprints can be seen around here. */
	public static int footprints() {
		return Footprints.count();
	}

	/** How much the fog consists of sand, 0 to 1. */
	public static float sandiness() {
		return sandiness * fog;
	}

	/** Mist, driving snow or sand all around, so that not even the sky is left. */
	static boolean isClosedIn() {
		Weather weather = SeasonClock.weather();
		return fog > 0.05F && (sandiness > 0.05F || MistView.thickness() > 0.45F || weather == Weather.FOG || weather == Weather.BLIZZARD);
	}

	/** How far one can see through it, in blocks. */
	public static float fogDistance() {
		return fogDistance;
	}

	/** A pale veil over the picture, for shader packs that leave out the fog of the game. */
	static void renderVeil(GuiGraphics graphics, float partialTick) {
		float strength = fog(partialTick);
		if (strength > 0.0F && ShaderSupport.isActive()) {
			float density = Mth.clamp(1.0F - fogDistance / 110.0F, 0.0F, 1.0F) * strength;
			int color = sandiness > 0.3F ? 0xD2B078 : SeasonClock.weather() == Weather.BLIZZARD || SeasonClock.weather() == Weather.SNOWFALL ? 0xE8EEF4 : 0xB4BAC0;
			graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.round(density * 130.0F) << 24 | color);
		}
	}

	static void tick(Minecraft client, ClientLevel level) {
		RandomSource random = level.getRandom();
		BlockPos eye = client.gameRenderer.getMainCamera().getBlockPosition();
		boolean here = level.dimension() == Level.OVERWORLD && SeasonClock.isRunning();
		boolean outside = level.getHeight(Heightmap.Types.MOTION_BLOCKING, eye.getX(), eye.getZ()) <= eye.getY() + 1;
		Weather weather = here ? SeasonClock.weather() : Weather.CLEAR;
		float severity = SeasonClock.severity();
		if (weather == Weather.BLIZZARD && !SeasonClock.isCold(level.getBiome(eye).value(), eye)) {
			weather = Weather.CLEAR;
		}

		float sand = Sandstorm.strengthAt(level, eye);
		sandiness = Mth.approach(sandiness, sand > 0.0F ? outside ? 1.0F : 0.4F : 0.0F, 0.01F);
		float wanted = sand > 0.0F ? Math.min(1.0F, sand * 1.5F) * (outside ? 1.0F : 0.35F) : switch (weather) {
			case BLIZZARD, FOG -> outside ? 1.0F : 0.35F;
			case DOWNPOUR, THUNDERSTORM, HAIL, SNOWFALL, TORNADO -> outside ? 0.5F * severity : 0.15F * severity;
			default -> 0.0F;
		};
		float distance = sand > 0.0F ? 78.0F - 62.0F * sand : switch (weather) {
			case BLIZZARD -> 60.0F - 32.0F * severity;
			case FOG -> 110.0F - 85.0F * severity;
			default -> 90.0F;
		};
		// Morning mist adds to whatever the weather does to the view.
		MistView.tick(client, level, eye, here);
		float mist = MistView.thickness() * (outside ? 1.0F : 0.6F);
		if (mist > 0.0F) {
			distance = wanted > 0.0F ? Math.min(distance, MistView.distance()) : MistView.distance();
			wanted = Math.max(wanted, Math.min(1.0F, mist * 1.8F));
		}
		previousFog = fog;
		fog = Mth.approach(fog, wanted, 0.01F);
		if (wanted > 0.0F) {
			fogDistance = Mth.approach(fogDistance, distance, 1.0F);
		}

		float wind = here ? SeasonClock.windStrength() : 0.0F;
		if (weather == Weather.BLIZZARD && outside) {
			// Shader packs often draw their own fog, so the snow itself has to close in.
			int flakes = Math.round((8.0F + 14.0F * severity) * (ShaderSupport.isActive() ? 2.5F : 1.0F));
			blow(level, eye, random, ParticleTypes.SNOWFLAKE, flakes, 0.4 + 0.5 * wind);
		}
		if (sand > 0.0F && outside) {
			blow(level, eye, random, SeasonBlocks.SAND_PARTICLE, Math.round((20.0F + 70.0F * sand) * (ShaderSupport.isActive() ? 1.8F : 1.0F)), 0.55 + 0.7 * wind);
		}
		if (weather == Weather.SLEET && level.isRaining() && outside) {
			// Wet flakes among the rain, falling fast and heavy.
			blow(level, eye, random, MoreParticles.SLEET, Math.round((30.0F + 50.0F * severity) * (ShaderSupport.isActive() ? 1.5F : 1.0F)), 0.15 + 0.35 * wind);
		}
		if (weather == Weather.HAIL && level.isRaining()) {
			hail(level, eye, random, 10 + Math.round(50.0F * severity));
		}
		AmbientSounds.tick(client, level, eye, outside);
		if (outside && wind > 0.85F && client.player != null && !client.player.isCrouching() && !client.player.isPassenger()
				&& !client.player.getAbilities().flying && !client.player.isInWater()) {
			// A full storm leans on you.
			Direction direction = SeasonClock.wind();
			client.player.push(direction.getStepX() * 0.008, 0.0, direction.getStepZ() * 0.008);
		}
		if (here) {
			PhaseDetails.tick(level, eye);
			SummerLife.tick(client, level, eye);
			Breath.tick(client, level, eye);
		}
		Outdoors.tick(client, level, eye, outside, here);
		float year = SeasonClock.year();
		if (here && year > 2.15F && year < 3.0F) {
			dropLeaves(level, eye, random, wind);
		}
	}

	private static void blow(ClientLevel level, BlockPos eye, RandomSource random, ParticleOptions particle, int count, double speed) {
		Direction wind = SeasonClock.wind();
		int shown = ParticleBudget.of(count, random);
		for (int i = 0; i < shown; i++) {
			double x = eye.getX() + (random.nextDouble() - 0.5) * 24.0 - wind.getStepX() * 5.0;
			double y = eye.getY() + (random.nextDouble() - 0.4) * 10.0;
			double z = eye.getZ() + (random.nextDouble() - 0.5) * 24.0 - wind.getStepZ() * 5.0;
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) <= y) {
				level.addParticle(particle, x, y, z, wind.getStepX() * speed, -0.05, wind.getStepZ() * speed);
			}
		}
	}

	private static void hail(ClientLevel level, BlockPos eye, RandomSource random, int count) {
		int shown = ParticleBudget.of(count, random);
		for (int i = 0; i < shown; i++) {
			double x = eye.getX() + (random.nextDouble() - 0.5) * 36.0;
			double z = eye.getZ() + (random.nextDouble() - 0.5) * 36.0;
			double y = eye.getY() + 8.0 + random.nextDouble() * 8.0;
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) <= y) {
				level.addParticle(SeasonBlocks.HAIL_PARTICLE, x, y, z, 0.0, 0.0, 0.0);
			}
		}
	}

	private static void dropLeaves(ClientLevel level, BlockPos eye, RandomSource random, float wind) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int tries = ParticleBudget.of(Math.round(LEAF_TRIES * (0.5F + 2.0F * wind)), random);
		for (int i = 0; i < tries; i++) {
			pos.set(eye.getX() + random.nextInt(LEAF_RADIUS * 2 + 1) - LEAF_RADIUS,
					eye.getY() + random.nextInt(LEAF_RADIUS + 1) - LEAF_RADIUS / 4,
					eye.getZ() + random.nextInt(LEAF_RADIUS * 2 + 1) - LEAF_RADIUS);
			if (BareTrees.sheds(level.getBlockState(pos).getBlock()) && level.getBlockState(pos.move(Direction.DOWN)).isAir()) {
				level.addParticle(SeasonBlocks.LEAF_PARTICLE, pos.getX() + random.nextDouble(), pos.getY() + 0.95,
						pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0);
			}
		}
	}
}
