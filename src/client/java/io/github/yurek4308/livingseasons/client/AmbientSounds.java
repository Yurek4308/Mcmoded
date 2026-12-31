package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Sandstorm;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.SkyShow;
import io.github.yurek4308.livingseasons.SledEntity;
import io.github.yurek4308.livingseasons.TornadoEntity;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Sounds that go on for a while and swell with the weather: wind, storms, cicadas, crickets, a gliding sled. */
public final class AmbientSounds {
	/** One endless sound around the listener. It starts when it is wanted and stops when it has faded. */
	private static final class Channel {
		final SoundEvent sound;
		final SoundSource source;
		final Supplier<Float> loudness;
		final Supplier<Float> pitch;
		Loop playing;

		Channel(SoundEvent sound, SoundSource source, Supplier<Float> loudness, Supplier<Float> pitch) {
			this.sound = sound;
			this.source = source;
			this.loudness = loudness;
			this.pitch = pitch;
		}
	}

	private static final List<Channel> CHANNELS = new ArrayList<>();
	/** 1 out in the open, less inside. */
	private static float exposure = 1.0F;
	private static float cicadas;
	private static float crickets;
	private static float cricketTempo = 1.0F;
	private static float aurora;
	/** How hard it rains here, 0 to 1. */
	private static float rain;
	private static float sand;
	/** What keeps the rain off: nothing, leaves or a roof, each from 0 to 1. */
	private static float open = 1.0F;
	private static float leaves;
	private static float roof;
	/** The wind moaning in a chimney: indoors, with a hearth near, when the wind is strong. */
	private static float chimney;
	private static boolean nearHearth;

	static {
		CHANNELS.add(new Channel(SeasonSounds.WIND, SoundSource.WEATHER, () -> {
			float wind = SeasonClock.weather() == Weather.BLIZZARD ? 0.0F : SeasonClock.windStrength();
			return wind < 0.2F ? 0.0F : (0.1F + 0.75F * wind) * exposure;
		}, () -> 0.8F + 0.4F * SeasonClock.windStrength()));
		CHANNELS.add(new Channel(SeasonSounds.BLIZZARD, SoundSource.WEATHER,
				() -> SeasonClock.weather() == Weather.BLIZZARD ? (0.45F + 0.45F * SeasonClock.severity()) * exposure : 0.0F,
				() -> 0.9F + 0.15F * SeasonClock.severity()));
		CHANNELS.add(new Channel(SeasonSounds.SANDSTORM, SoundSource.WEATHER, () -> sand * 0.95F * exposure, () -> 0.85F + 0.2F * sand));
		CHANNELS.add(new Channel(SeasonSounds.HAIL, SoundSource.WEATHER,
				() -> SeasonClock.weather() == Weather.HAIL ? (0.25F + 0.65F * SeasonClock.severity()) * (0.4F + 0.6F * exposure) : 0.0F,
				() -> 1.25F - 0.4F * SeasonClock.severity()));
		CHANNELS.add(new Channel(SeasonSounds.RAIN_SOFT, SoundSource.WEATHER,
				() -> rain <= 0.0F ? 0.0F : (0.22F + 0.2F * Math.min(1.0F, rain * 1.5F)) * (0.2F + 0.8F * open), () -> 1.0F));
		CHANNELS.add(new Channel(SeasonSounds.RAIN_HEAVY, SoundSource.WEATHER,
				() -> Math.max(0.0F, rain - 0.4F) * 0.95F * (0.22F + 0.78F * open), () -> 0.92F + 0.1F * rain));
		CHANNELS.add(new Channel(SeasonSounds.RAIN_ROOF, SoundSource.WEATHER, () -> (0.2F + 0.5F * rain) * roof * Math.min(1.0F, rain * 8.0F), () -> 1.0F));
		CHANNELS.add(new Channel(SeasonSounds.RAIN_LEAVES, SoundSource.WEATHER, () -> (0.2F + 0.45F * rain) * leaves * Math.min(1.0F, rain * 8.0F), () -> 1.0F));
		CHANNELS.add(new Channel(SeasonSounds.CICADAS, SoundSource.AMBIENT, () -> cicadas * 0.3F * exposure, () -> 1.0F));
		CHANNELS.add(new Channel(SeasonSounds.CRICKETS, SoundSource.AMBIENT, () -> crickets * 0.34F * exposure, () -> cricketTempo));
		CHANNELS.add(new Channel(SeasonSounds.ASH_STORM, SoundSource.WEATHER, NetherAir::wind, () -> 0.9F + 0.15F * NetherAir.wind()));
		CHANNELS.add(new Channel(SeasonSounds.AURORA, SoundSource.AMBIENT, () -> aurora * 0.35F * exposure, () -> 1.0F));
		CHANNELS.add(new Channel(SeasonSounds.CHIMNEY, SoundSource.WEATHER, () -> chimney * 0.7F, () -> 0.85F + 0.3F * SeasonClock.windStrength()));
	}

	private AmbientSounds() {
	}

	/** How loud the wind in the chimney is now, for the photographs to tell. */
	public static float chimney() {
		return chimney;
	}

	static void reset() {
		for (Channel channel : CHANNELS) {
			if (channel.playing != null) {
				channel.playing.end();
				channel.playing = null;
			}
		}
		cicadas = 0.0F;
		crickets = 0.0F;
		aurora = 0.0F;
		chimney = 0.0F;
		nearHearth = false;
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos ear, boolean outside) {
		boolean here = level.dimension() == Level.OVERWORLD && SeasonClock.isRunning();
		exposure = Mth.approach(exposure, outside ? 1.0F : 0.3F, 0.04F);
		float year = SeasonClock.year();
		float temperature = level.getBiome(ear).value().getBaseTemperature();
		boolean hot = here && year > 1.15F && year < 1.95F && !SeasonClock.weather().wet && temperature > 0.5F
				&& level.getSkyDarken() < 4 && ear.getY() > 50;
		cicadas = Mth.approach(cicadas, hot ? SeasonClock.weather() == Weather.HEATWAVE ? 1.0F : 0.6F : 0.0F, 0.01F);
		crickets = Mth.approach(crickets, here ? Math.max(SummerLife.crickets(level, ear), EclipseSky.crickets(level, ear)) : 0.0F, 0.01F);
		cricketTempo = here && crickets > 0.0F ? SummerLife.tempo(level, ear) : 1.0F;
		aurora = Mth.approach(aurora, here && SeasonClock.sky() == SkyShow.AURORA ? 1.0F : 0.0F, 0.01F);
		listenToRain(level, ear, outside);
		if (level.getGameTime() % 20L == 0L) {
			nearHearth = !outside && hearthNear(level, ear);
		}
		float gale = SeasonClock.weather() == Weather.BLIZZARD ? Math.max(0.75F, SeasonClock.windStrength()) : SeasonClock.windStrength();
		chimney = Mth.approach(chimney, here && nearHearth && !outside ? Mth.clamp((gale - 0.4F) * 1.8F, 0.0F, 1.0F) : 0.0F, 0.02F);
		sand = Mth.approach(sand, here ? Sandstorm.strengthAt(level, ear) : 0.0F, 0.01F);
		for (Channel channel : CHANNELS) {
			float wanted = here || channel.sound == SeasonSounds.ASH_STORM ? channel.loudness.get() * (float) SeasonConfig.get().weatherVolume : 0.0F;
			if (channel.playing != null && channel.playing.isStopped()) {
				channel.playing = null;
			}
			if (channel.playing == null && wanted > 0.01F) {
				channel.playing = new Loop(channel.sound, channel.source, channel.pitch);
				client.getSoundManager().play(channel.playing);
			}
			if (channel.playing != null) {
				channel.playing.wanted = wanted;
			}
		}
	}

	/** A fireplace, stove or campfire, burning or not, a few blocks away: a chimney goes up from it. */
	private static boolean hearthNear(ClientLevel level, BlockPos ear) {
		for (BlockPos pos : BlockPos.betweenClosed(ear.offset(-6, -3, -6), ear.offset(6, 3, 6))) {
			net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof io.github.yurek4308.livingseasons.FireplaceBlock || state.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock) {
				return true;
			}
		}
		return false;
	}

	/** Rain sounds different in the open, under a tree and in a house. High ceilings swallow it. */
	private static void listenToRain(ClientLevel level, BlockPos ear, boolean outside) {
		float wanted = 0.0F;
		if (SeasonConfig.get().weatherSounds && level.isRaining()
				&& level.getBiome(ear).value().getPrecipitationAt(ear) == Biome.Precipitation.RAIN) {
			Weather weather = SeasonClock.weather();
			float severity = SeasonClock.severity();
			wanted = switch (weather) {
				case DRIZZLE -> 0.12F + 0.15F * severity;
				case RAIN -> 0.35F + 0.35F * severity;
				case DOWNPOUR, TORNADO -> 0.8F + 0.2F * severity;
				case THUNDERSTORM -> 0.65F + 0.3F * severity;
				case HAIL -> 0.3F;
				default -> 0.5F;
			};
		}
		rain = Mth.approach(rain, wanted, 0.008F);
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, ear.getX(), ear.getZ());
		boolean crown = !outside && level.getBlockState(new BlockPos(ear.getX(), top - 1, ear.getZ())).getBlock() instanceof LeavesBlock;
		float near = 1.0F / (1.0F + Math.max(0, top - ear.getY() - 3) * 0.12F);
		open = Mth.approach(open, outside ? 1.0F : crown ? 0.55F : 0.0F, 0.05F);
		leaves = Mth.approach(leaves, crown ? near : 0.0F, 0.05F);
		roof = Mth.approach(roof, !outside && !crown ? near : 0.0F, 0.05F);
	}

	static void follow(Entity entity) {
		if (entity instanceof SledEntity sled) {
			Minecraft.getInstance().getSoundManager().play(new SledLoop(sled));
		} else if (entity instanceof TornadoEntity tornado) {
			Minecraft.getInstance().getSoundManager().play(new TornadoLoop(tornado));
		}
	}

	private static final class Loop extends AbstractTickableSoundInstance {
		private final Supplier<Float> pitchNow;
		float wanted;

		Loop(SoundEvent sound, SoundSource source, Supplier<Float> pitchNow) {
			super(sound, source, SoundInstance.createUnseededRandom());
			this.pitchNow = pitchNow;
			looping = true;
			delay = 0;
			relative = true;
			attenuation = Attenuation.NONE;
			volume = 0.001F;
			pitch = pitchNow.get();
		}

		@Override
		public void tick() {
			volume = Mth.approach(volume, wanted, 0.012F);
			pitch = Mth.approach(pitch, pitchNow.get(), 0.004F);
			if (volume <= 0.0F && wanted <= 0.0F) {
				stop();
			}
		}

		void end() {
			stop();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}

	/** The hiss of the runners, louder and higher with speed. */
	private static final class SledLoop extends AbstractTickableSoundInstance {
		private final SledEntity sled;

		SledLoop(SledEntity sled) {
			super(SeasonSounds.SLED, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
			this.sled = sled;
			looping = true;
			delay = 0;
			volume = 0.0F;
			place();
		}

		private void place() {
			x = sled.getX();
			y = sled.getY();
			z = sled.getZ();
		}

		@Override
		public void tick() {
			if (sled.isRemoved()) {
				stop();
				return;
			}
			place();
			float speed = sled.isGliding() ? (float) sled.speed() : 0.0F;
			volume = Mth.approach(volume, Mth.clamp(speed * 0.9F, 0.0F, 0.9F), 0.06F);
			pitch = 0.75F + 0.45F * Mth.clamp(speed / 1.3F, 0.0F, 1.0F);
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}

	private static final class TornadoLoop extends AbstractTickableSoundInstance {
		private final TornadoEntity tornado;

		TornadoLoop(TornadoEntity tornado) {
			super(SeasonSounds.TORNADO, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
			this.tornado = tornado;
			looping = true;
			delay = 0;
			volume = 0.0F;
			tick();
		}

		@Override
		public void tick() {
			if (tornado.isRemoved()) {
				stop();
				return;
			}
			x = tornado.getX();
			y = tornado.getY() + 4.0;
			z = tornado.getZ();
			volume = tornado.power(1.0F) * (0.6F + 0.4F * tornado.severity()) * (float) SeasonConfig.get().weatherVolume;
			pitch = 0.85F + 0.15F * tornado.severity();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
