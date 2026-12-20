package io.github.yurek4308.livingseasons;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

/**
 * Some mornings are misty, about one of three in spring and autumn. In the evening it is decided whether the next one
 * will be, so that a barometer can tell. Where the mist lies, players see for themselves: thick over rivers and swamps,
 * thin on hills.
 */
public final class MorningMist {
	/** A drifting wisp. */
	public static final SimpleParticleType PUFF = Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id("mist"), FabricParticleTypes.simple());
	private static final int DAY = 24000;
	/** When the next morning is decided. */
	private static final int EVENING = 13000;
	private static final int RISES = 21200;
	private static final int THICK = 23200;
	private static final int THINS = DAY + 700;
	private static final int GONE = DAY + 3800;
	private static final float STRONG_WIND = 0.45F;
	private static final int SHOW = 8 * 1200;
	private static final float CHANGE = 0.1F;

	private static volatile float now;
	private static volatile float coming;
	/** How many more ticks a mist stays that somebody has called with the command. */
	private static int shown;

	private MorningMist() {
	}

	/** How thick the mist is over a river at the moment, 0 to 1. */
	public static float now() {
		return now;
	}

	/** How thick it will be next morning, 0 if it will be clear or nobody knows yet. */
	public static float coming() {
		return coming;
	}

	public static void receive(float thickness, float expected) {
		now = thickness;
		coming = expected;
	}

	/** How likely a morning is misty. Wet ground helps. */
	public static float chance(Phase phase, float wetness) {
		float usual = switch (phase) {
			case FIRST_THAW, WINTER_THAW -> 0.2F;
			case SPRING, BLOSSOM -> 0.3F;
			case EARLY_SUMMER, LATE_SUMMER -> 0.17F;
			case HIGH_SUMMER -> 0.1F;
			case INDIAN_SUMMER -> 0.36F;
			case GOLDEN_AUTUMN -> 0.38F;
			case FIRST_FROSTS -> 0.25F;
			default -> 0.0F;
		};
		return usual * (0.85F + 0.75F * wetness);
	}

	/** How much of the morning's mist there is at this time of the day. It rises before dawn and melts away in the sun. */
	public static float curve(long dayTime) {
		float time = Math.floorMod(dayTime - EVENING, (long) DAY) + EVENING;
		return smooth((time - RISES) / (THICK - RISES)) * (1.0F - smooth((time - THINS) / (GONE - THINS)));
	}

	private static float smooth(float share) {
		return (float) Mth.smoothstep(Mth.clamp(share, 0.0F, 1.0F));
	}

	private static boolean allows(Weather weather) {
		return !weather.wet && weather != Weather.HEATWAVE && weather != Weather.WINDY && weather != Weather.BLIZZARD;
	}

	/** Called every second. */
	static void tick(ServerLevel level, NatureData data, int interval) {
		long dayTime = level.getDayTime();
		long morning = Math.floorDiv(dayTime - EVENING, (long) DAY);
		if (data.mistDay() != morning) {
			data.setMist(morning, decide(dayTime, level.getRandom()));
		}
		shown = Math.max(0, shown - interval);
		float wanted = 0.0F;
		if (SeasonConfig.get().morningMist && SeasonClock.isRunning()) {
			if (allows(SeasonClock.weather()) && SeasonClock.windStrength() < STRONG_WIND) {
				wanted = data.mist() * curve(dayTime);
			}
			wanted = Math.max(wanted, Math.min(1.0F, shown / 1200.0F));
		}
		boolean early = Math.floorMod(dayTime, (long) DAY) >= EVENING;
		tell(level, Mth.approach(now, wanted, CHANGE), early && SeasonConfig.get().morningMist ? data.mist() : 0.0F);
	}

	private static float decide(long dayTime, RandomSource random) {
		int ahead = Math.max(0, THICK - (int) Math.floorMod(dayTime, (long) DAY));
		if (!allows(Outlook.in(ahead).weather()) || random.nextFloat() >= chance(SeasonClock.phase(), SeasonClock.wetness())) {
			return 0.0F;
		}
		return 0.6F + 0.4F * random.nextFloat();
	}

	private static void tell(ServerLevel level, float thickness, float expected) {
		if (thickness == now && expected == coming) {
			return;
		}
		receive(thickness, expected);
		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			tell(player);
		}
	}

	private static void tell(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, MistPayload.TYPE)) {
			ServerPlayNetworking.send(player, new MistPayload(now, coming));
		}
	}

	/** /season mist [off] */
	static LiteralArgumentBuilder<CommandSourceStack> command() {
		return Commands.literal("mist").requires(source -> source.hasPermission(2))
				.executes(context -> show(context.getSource(), SHOW))
				.then(Commands.literal("off").executes(context -> show(context.getSource(), 0)));
	}

	private static int show(CommandSourceStack source, int ticks) {
		ServerLevel level = source.getServer().overworld();
		shown = ticks;
		if (ticks == 0) {
			NatureData data = NatureData.get(level);
			data.setMist(data.mistDay(), 0.0F);
		}
		tell(level, ticks > 0 ? 1.0F : 0.0F, ticks > 0 ? coming : 0.0F);
		source.sendSuccess(() -> Component.translatable(ticks > 0 ? "livingseasons.command.mist" : "livingseasons.command.mist_off"), true);
		return 1;
	}

	/** A line for forecasts, or null if the next morning will be clear. */
	@Nullable
	public static Component outlook() {
		return coming <= 0.0F ? null : Component.translatable("livingseasons.mist.tomorrow");
	}

	static void forget() {
		shown = 0;
		receive(0.0F, 0.0F);
	}

	static void init() {
		PayloadTypeRegistry.playS2C().register(MistPayload.TYPE, MistPayload.CODEC);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> tell(handler.player));
	}
}
