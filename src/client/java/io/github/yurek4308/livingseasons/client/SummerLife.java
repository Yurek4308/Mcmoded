package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.CatchPayload;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Fireflies;
import io.github.yurek4308.livingseasons.Firefly;
import io.github.yurek4308.livingseasons.Ground;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** What makes a summer: butterflies over the flowers by day, fireflies, moths and crickets by night. */
public final class SummerLife {
	/** Lamps at least this bright attract moths. */
	static final int BRIGHT = 10;
	private static final int REACH = 22;
	private static final int MOST_FIREFLIES = 140;
	private static final int MOST_BUTTERFLIES = 12;
	private static final int MOST_MOTHS = 6;
	private static final int MOST_CRICKETS = 4;
	private static final double CATCH_REACH = 4.0;
	private static final int CATCH_TICKS = 8;

	/** A cricket in the grass, which falls silent when somebody comes close. */
	private static final class Cricket {
		final BlockPos pos;
		final float pitch;
		int wait;
		int songs;

		Cricket(BlockPos pos, RandomSource random) {
			this.pos = pos;
			pitch = 0.92F + random.nextFloat() * 0.16F;
			wait = random.nextInt(40);
			songs = 6 + random.nextInt(14);
		}
	}

	private static final List<Cricket> CRICKETS = new ArrayList<>();
	private static int hand;

	private SummerLife() {
	}

	static void reset() {
		CRICKETS.clear();
		FireflyParticle.reset();
		ButterflyParticle.reset();
	}

	public static int fireflies() {
		return FireflyParticle.count();
	}

	public static int fireflies(Firefly kind) {
		return FireflyParticle.count(kind);
	}

	public static int butterflies() {
		return ButterflyParticle.count(false);
	}

	public static int moths() {
		return ButterflyParticle.count(true);
	}

	private static int time(Level level) {
		return (int) (level.getDayTime() % 24000L);
	}

	private static boolean isStillAndDry(Level level) {
		return SeasonClock.isRunning() && level.dimension() == Level.OVERWORLD && !level.isRaining() && !SeasonClock.weather().wet && SeasonClock.windStrength() < 0.6F;
	}

	static boolean isButterflyTime(Level level) {
		float year = SeasonClock.year();
		return isStillAndDry(level) && year > 0.6F && year < 2.25F && time(level) > 800 && time(level) < 11800;
	}

	static boolean isMothTime(Level level) {
		float year = SeasonClock.year();
		return isStillAndDry(level) && year > 0.9F && year < 2.3F && time(level) > 12800 && time(level) < 22800;
	}

	/** How loud the crickets are, 0 to 1. Warm nights in late summer are the loudest. */
	static float crickets(Level level, BlockPos ear) {
		float year = SeasonClock.year();
		int time = time(level);
		if (!SeasonConfig.get().crickets || !SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD || year < 1.05F || year > 2.45F || time < 12300 || time > 23300
				|| SeasonClock.weather().wet || level.isRaining() || ear.getY() < 50 || !level.getBiome(ear).value().hasPrecipitation()) {
			return 0.0F;
		}
		float warmth = Mth.clamp((Climate.outdoorTemperature(level, ear) - 6.0F) / 8.0F, 0.0F, 1.0F);
		return warmth * Mth.clamp((time - 12300) / 700.0F, 0.0F, 1.0F) * Mth.clamp((year - 1.05F) / 0.25F, 0.3F, 1.0F);
	}

	/** Crickets sing faster on warm nights. */
	static float tempo(Level level, BlockPos ear) {
		return Mth.clamp(0.82F + (Climate.outdoorTemperature(level, ear) - 8.0F) * 0.013F, 0.82F, 1.08F);
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos eye) {
		SeasonConfig config = SeasonConfig.get();
		RandomSource random = level.getRandom();
		if (config.fireflies) {
			releaseFireflies(level, eye, random);
		}
		if (config.butterflies) {
			releaseButterflies(level, eye, random);
		}
		sing(level, eye, random);
		hand--;
		if (client.player != null && client.options.keyUse.isDown() && client.screen == null && hand <= 0 && client.player.getMainHandItem().is(Items.GLASS_BOTTLE)
				&& ClientPlayNetworking.canSend(CatchPayload.TYPE)) {
			Firefly caught = FireflyParticle.catchOne(client.player.getEyePosition(), client.player.getViewVector(1.0F), CATCH_REACH);
			if (caught != null) {
				hand = CATCH_TICKS;
				ClientPlayNetworking.send(new CatchPayload(caught));
			}
		}
	}

	private static BlockPos groundNear(ClientLevel level, BlockPos eye, RandomSource random, int reach) {
		int x = eye.getX() + random.nextInt(reach * 2 + 1) - reach;
		int z = eye.getZ() + random.nextInt(reach * 2 + 1) - reach;
		return new BlockPos(x, Ground.height(level, x, z), z);
	}

	private static void releaseFireflies(ClientLevel level, BlockPos eye, RandomSource random) {
		float abundance = Fireflies.abundance(level, eye);
		if (abundance <= 0.0F || FireflyParticle.count() >= MOST_FIREFLIES * abundance) {
			return;
		}
		for (int i = 0; i < 6; i++) {
			BlockPos pos = groundNear(level, eye, random, REACH);
			if (Math.abs(pos.getY() - eye.getY()) > 14) {
				continue;
			}
			BlockState below = level.getBlockState(pos.below());
			boolean water = below.getFluidState().is(FluidTags.WATER);
			if (!water && !below.is(BlockTags.DIRT)) {
				continue;
			}
			for (int look = 0; look < 4 && !water; look++) {
				water = level.getFluidState(pos.offset(random.nextInt(11) - 5, -1 - random.nextInt(2), random.nextInt(11) - 5)).is(FluidTags.WATER);
			}
			boolean grass = level.getBlockState(pos).getBlock() instanceof BushBlock;
			boolean woods = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - pos.getY() > 2;
			float likely = water ? 0.9F : grass ? 0.5F : woods ? 0.4F : 0.16F;
			if (random.nextFloat() < likely * abundance) {
				Firefly kind = kindAt(level, pos, grass, random);
				level.addParticle(SeasonBlocks.FIREFLY_PARTICLE, pos.getX() + random.nextDouble(), pos.getY() + Mth.lerp(random.nextFloat(), kind.lowest, kind.highest),
						pos.getZ() + random.nextDouble(), kind.ordinal(), 0.0, 0.0);
			}
		}
	}

	/** Swamps have choirs, woods have ghosts and lights between the branches, and meadows have the rest. */
	private static Firefly kindAt(ClientLevel level, BlockPos pos, boolean grass, RandomSource random) {
		Holder<Biome> biome = level.getBiome(pos);
		int dice = random.nextInt(100);
		if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) {
			return dice < 80 ? Firefly.CHOIR : dice < 90 || !grass ? Firefly.MEADOW : Firefly.GLOWWORM;
		}
		int crown = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - pos.getY();
		if (crown > 2) {
			boolean dark = biome.is(Biomes.DARK_FOREST) || biome.is(BiomeTags.IS_TAIGA);
			if (dice < (dark ? 55 : 35)) {
				return Firefly.GHOST;
			}
			return dice < 80 && crown > 3 ? Firefly.CANOPY : Firefly.GLOWWORM;
		}
		return dice < 66 ? Firefly.MEADOW : dice < 88 || !grass ? Firefly.DIPPER : Firefly.GLOWWORM;
	}

	private static void releaseButterflies(ClientLevel level, BlockPos eye, RandomSource random) {
		if (ButterflyParticle.count(false) < MOST_BUTTERFLIES && isButterflyTime(level)) {
			for (int i = 0; i < 2; i++) {
				BlockPos pos = groundNear(level, eye, random, 16);
				if (level.getBlockState(pos).is(BlockTags.FLOWERS) && Math.abs(pos.getY() - eye.getY()) < 12 && random.nextInt(4) == 0
						&& Climate.outdoorTemperature(level, pos) > 11.0F) {
					level.addParticle(SeasonBlocks.BUTTERFLY_PARTICLE, pos.getX() + 0.5, pos.getY() + 0.62, pos.getZ() + 0.5, 0.0, 0.0, 0.0);
				}
			}
		}
		if (random.nextInt(8) == 0 && ButterflyParticle.count(true) < MOST_MOTHS && isMothTime(level)) {
			BlockPos lamp = followLight(level, eye.offset(random.nextInt(33) - 16, random.nextInt(9) - 4, random.nextInt(33) - 16));
			if (lamp != null && level.getBrightness(LightLayer.SKY, lamp) > 7 && Climate.outdoorTemperature(level, lamp) > 8.0F) {
				level.addParticle(SeasonBlocks.MOTH_PARTICLE, lamp.getX() + 0.5, lamp.getY() + 0.5, lamp.getZ() + 0.5, 0.0, 0.0, 0.0);
			}
		}
	}

	/** Goes where it gets brighter, as a moth does, until it finds the lamp. */
	@Nullable
	private static BlockPos followLight(ClientLevel level, BlockPos start) {
		BlockPos pos = start;
		int light = level.getBrightness(LightLayer.BLOCK, pos);
		for (int step = 0; step < 12 && light >= 4; step++) {
			BlockState state = level.getBlockState(pos);
			if (state.getLightEmission() >= BRIGHT && state.getFluidState().isEmpty()) {
				return pos;
			}
			BlockPos brighter = null;
			for (Direction side : Direction.values()) {
				int there = level.getBrightness(LightLayer.BLOCK, pos.relative(side));
				if (there > light) {
					light = there;
					brighter = pos.relative(side);
				}
			}
			if (brighter == null) {
				return null;
			}
			pos = brighter;
		}
		return null;
	}

	private static void sing(ClientLevel level, BlockPos ear, RandomSource random) {
		float loudness = crickets(level, ear);
		if (loudness <= 0.1F) {
			CRICKETS.clear();
			return;
		}
		if (CRICKETS.size() < MOST_CRICKETS && random.nextInt(20) == 0) {
			BlockPos pos = groundNear(level, ear, random, 14);
			if (level.getBlockState(pos.below()).is(BlockTags.DIRT) && Math.abs(pos.getY() - ear.getY()) < 10) {
				CRICKETS.add(new Cricket(pos, random));
			}
		}
		for (Iterator<Cricket> all = CRICKETS.iterator(); all.hasNext(); ) {
			Cricket cricket = all.next();
			double distance = cricket.pos.distSqr(ear);
			if (distance < 12.0) {
				cricket.wait = 60;
			}
			if (cricket.wait-- > 0) {
				continue;
			}
			cricket.wait = 14 + random.nextInt(22) + (random.nextInt(5) == 0 ? 60 : 0);
			level.playLocalSound(cricket.pos.getX() + 0.5, cricket.pos.getY() + 0.2, cricket.pos.getZ() + 0.5, SeasonSounds.CRICKET, SoundSource.AMBIENT,
					0.55F * loudness * (float) SeasonConfig.get().weatherVolume, cricket.pitch * tempo(level, ear), false);
			if (cricket.songs-- <= 0 || distance > 900.0) {
				all.remove();
			}
		}
	}
}
