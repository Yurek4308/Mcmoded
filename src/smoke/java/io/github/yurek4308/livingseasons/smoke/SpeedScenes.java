package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.FallingStarEntity;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonEntities;
import io.github.yurek4308.livingseasons.Setting;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.Speed;
import io.github.yurek4308.livingseasons.TornadoEntity;
import io.github.yurek4308.livingseasons.client.ClientWeather;
import io.github.yurek4308.livingseasons.client.LightMode;
import io.github.yurek4308.livingseasons.client.ParticleBudget;
import io.github.yurek4308.livingseasons.client.SettingsScreen;
import io.github.yurek4308.livingseasons.client.SnowCover;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.ObjIntConsumer;

/**
 * Measures what the mod costs in hard places. Each place is measured in turn with all its looks (P), in the light mode
 * (L), with its looks switched off (O) and with all its looks at the normal speed of change (N). The runner draws on
 * the processor, so the numbers only compare with each other.
 */
final class SpeedScenes {
	/** Frames measured for each way of looking, after things have settled. */
	private static final int FRAMES = 100;
	/** Ticks of each way at least, so that the averages of the server cover only that way. */
	private static final int LEAST_TICKS = 100;
	private static final int SETTLE = 100;
	/** After a jump in the year the colours and the world need longer. */
	private static final int SETTLE_AFTER_JUMP = 240;
	/** A way that never gets its frames ends after this. */
	private static final int MOST_TICKS = 900;
	private static final int UNLIMITED_FRAMES = 260;
	private static final boolean SHADERS = Boolean.getBoolean("livingseasons.shaders");
	private static final String[] HERD = {"cow", "sheep", "pig", "horse", "villager", "wolf", "chicken", "llama"};

	@Nullable
	private static Bench running;
	private static volatile BlockPos valley = BlockPos.ZERO;
	/** The player's own looks, given back after every place. */
	private static final Map<String, Double> OWN = new HashMap<>();
	private static final Map<String, Bench> BENCHES = new HashMap<>();
	private static final int[] QUERIES = new int[2];
	private static int frameCount;
	private static boolean queryOpen;
	private static int ownFrameLimit;
	private static boolean ownVsync;

	private SpeedScenes() {
	}

	static List<Extra> all() {
		listen();
		return List.of(
				bench("55-speed-summer", "PLON", true, true).at(-4, 22, -34, 0.0F, 30.0F).start(stage -> {
					valley = stage.valley();
					stage.year(1.2F);
					stage.command("season weather clear");
					stage.command("time set 6000");
				}),
				bench("55-speed-rain", "PO", false, false).at(-23, 2, -9, 0.0F, -4.0F).start(stage -> stage.command("season weather downpour severe 20")),
				bench("55-speed-tornado", "PO", false, false).at(0, 8, 30, 180.0F, -12.0F).start(stage -> {
					stage.year(1.5F);
					stage.command("season wind east 80");
					stage.command("season weather tornado extreme 5");
				}).everyTick(also((client, step) -> holdTornado(client))),
				bench("55-speed-splashes", "PO", false, false).at(-2, 3, -24, 0.0F, 30.0F).start(stage -> {
					stage.command("season weather clear");
					stage.command("kill @e[type=livingseasons:tornado]");
					for (int i = 0; i < 6; i++) {
						BlockPos pos = stage.at(-5 + i * 2, 9, -14);
						stage.command("summon minecraft:cow %d %d %d {Tags:[\"diver\"],Silent:1b,PersistenceRequired:1b}".formatted(pos.getX(), pos.getY(), pos.getZ()));
					}
				}).everyTick(also((client, step) -> {
					if (step % 30 == 0) {
						lift(client, "diver", 9);
					}
				})),
				bench("55-speed-autumn", "PLO", true, true).at(-4, 22, -34, 0.0F, 30.0F).start(stage -> {
					stage.command("kill @e[tag=diver]");
					stage.year(2.78F);
					stage.command("season weather clear");
					stage.command("season wind east 30");
				}),
				bench("55-speed-mist", "PLO", true, false).at(5, 2, -29, 8.0F, 4.0F).start(stage -> NatureScenes.misty(stage, 23150)),
				bench("55-speed-winter", "PLON", true, false).at(-4, 22, -34, 0.0F, 30.0F).start(stage -> {
					stage.year(3.2F);
					stage.command("time set 6000");
					for (int x = -40; x <= 40; x++) {
						for (int z = -40; z <= 40; z++) {
							BlockPos ground = stage.at(x, 0, z);
							Snow.add(stage.level(), ground.getX(), ground.getZ(), 5, 8, false);
						}
					}
					stage.command("season weather blizzard extreme 20");
				}),
				bench("55-look-winter", "PL", false, true).at(-4, 22, -34, 0.0F, 30.0F).start(stage -> {
					stage.command("season weather clear");
					stage.command("weather clear");
				}),
				bench("55-speed-footprints", "PLO", false, false).at(-13, 4, -31, -80.0F, 38.0F).start(stage -> {
					for (int i = 0; i < 16; i++) {
						BlockPos pos = stage.at(-24 + i % 4 * 2, 2, -36 + i / 4 * 3);
						stage.command("summon minecraft:%s %d %d %d {Tags:[\"walker\"],NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[-90f,0f]}"
								.formatted(HERD[i % HERD.length], pos.getX(), pos.getY(), pos.getZ()));
					}
				}).everyTick(also(SpeedScenes::walk)),
				bench("55-speed-herd", "PLO", false, false).at(-4, 4, -40, 0.0F, 18.0F).start(stage -> {
					stage.command("kill @e[tag=walker]");
					stage.command("season weather snowfall severe 20");
					for (int i = 0; i < 40; i++) {
						BlockPos pos = stage.at(-12 + i % 10 * 3, 2, -34 + i / 10 * 3);
						stage.command("summon minecraft:%s %d %d %d {Tags:[\"snowy_herd\"],NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]}"
								.formatted(HERD[i % HERD.length], pos.getX(), pos.getY(), pos.getZ()));
					}
				}).everyTick(also((client, step) -> {
					for (Entity entity : client.level.entitiesForRendering()) {
						if (entity instanceof LivingEntity) {
							SnowCover.bury(entity, 1.0F);
						}
					}
				})),
				bench("55-speed-ash", "PO", false, false).start(stage -> {
					stage.command("kill @e[tag=snowy_herd]");
					WorldScenes.inNether(stage, 2.5F, 2000L, 4000L);
				}),
				bench("55-speed-stars", "PO", false, false).start(stage -> WorldScenes.inEnd(stage, 2.6F, 3000L, -14.0F)).everyTick(also((client, step) -> {
					if (step % 13 == 0) {
						MinecraftServer server = client.getSingleplayerServer();
						server.execute(() -> FallingStarEntity.drop(server.getLevel(Level.END), OtherWorldSites.END.offset(step * 7 % 33 - 16, 1, 4 - step * 5 % 27)));
					}
				})),
				settings("55-settings-0-pretty", LightMode.PRETTY).at(0, 2, -8, 0.0F, 4.0F).start(stage -> stage.year(1.2F)),
				settings("55-settings-1-balanced", LightMode.BALANCED),
				settings("55-settings-2-light", LightMode.LIGHT).check(client -> LightMode.set(LightMode.PRETTY)));
	}

	/** The settings screen, on the page of looks, with the button at one step. */
	private static Extra settings(String name, int step) {
		return new Extra(name, 30).everyTick((client, at) -> {
			if (at == 1) {
				LightMode.set(step);
				client.setScreen(SettingsScreen.at(5));
			}
		});
	}

	/**
	 * A place to measure in the given ways.
	 *
	 * @param jump whether the scene jumps to another time of the year, so that the world needs longer to settle
	 * @param pictures whether to photograph it with all looks and in the light mode
	 */
	private static Extra bench(String name, String ways, boolean jump, boolean pictures) {
		Bench bench = new Bench(name, ways, jump, pictures);
		BENCHES.put(name, bench);
		return new Extra(name, ways.length() * (MOST_TICKS + SETTLE) + SETTLE_AFTER_JUMP).noPhoto().everyTick(also((client, step) -> { }))
				.until(() -> bench.done);
	}

	/** Measures the scene that is running, and does something more in every tick. */
	private static ObjIntConsumer<Minecraft> also(ObjIntConsumer<Minecraft> more) {
		return (client, step) -> {
			Bench bench = BENCHES.get(SmokeRun.current());
			if (bench != null) {
				if (running != bench) {
					begin(client, bench);
				}
				bench.tick(client);
			}
			more.accept(client, step);
		};
	}

	private static void begin(Minecraft client, Bench bench) {
		running = bench;
		if (OWN.isEmpty()) {
			for (Setting setting : Setting.all()) {
				if (!setting.world) {
					OWN.put(setting.name, setting.get(SeasonConfig.get()));
				}
			}
		}
		if (client.options.framerateLimit().get() != UNLIMITED_FRAMES) {
			ownFrameLimit = client.options.framerateLimit().get();
			ownVsync = client.options.enableVsync().get();
		}
		client.options.framerateLimit().set(UNLIMITED_FRAMES);
		client.options.enableVsync().set(false);
	}

	/** Measures frames, ticks and the drawing of the mod, between listeners that run before and after it. */
	private static void listen() {
		ResourceLocation before = LivingSeasons.id("speed_before");
		ResourceLocation after = LivingSeasons.id("speed_after");
		ClientTickEvents.START_CLIENT_TICK.addPhaseOrdering(before, Event.DEFAULT_PHASE);
		ClientTickEvents.END_CLIENT_TICK.addPhaseOrdering(before, Event.DEFAULT_PHASE);
		ClientTickEvents.END_CLIENT_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, after);
		ClientTickEvents.START_CLIENT_TICK.register(before, client -> measuring().ifPresent(bench -> bench.tickStart = System.nanoTime()));
		ClientTickEvents.END_CLIENT_TICK.register(before, client -> measuring().ifPresent(bench -> {
			long now = System.nanoTime();
			bench.gameTickNanos += now - bench.tickStart;
			bench.tickStart = now;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(after, client -> measuring().ifPresent(bench -> {
			bench.modTickNanos += System.nanoTime() - bench.tickStart;
			bench.measuredTicks++;
		}));
		WorldRenderEvents.AFTER_ENTITIES.addPhaseOrdering(before, Event.DEFAULT_PHASE);
		WorldRenderEvents.AFTER_ENTITIES.addPhaseOrdering(Event.DEFAULT_PHASE, after);
		WorldRenderEvents.AFTER_TRANSLUCENT.addPhaseOrdering(before, Event.DEFAULT_PHASE);
		WorldRenderEvents.AFTER_TRANSLUCENT.addPhaseOrdering(Event.DEFAULT_PHASE, after);
		WorldRenderEvents.AFTER_ENTITIES.register(before, context -> measuring().ifPresent(bench -> bench.drawStart = System.nanoTime()));
		WorldRenderEvents.AFTER_ENTITIES.register(after, context -> measuring().ifPresent(bench -> bench.drawNanos += System.nanoTime() - bench.drawStart));
		WorldRenderEvents.AFTER_TRANSLUCENT.register(before, context -> measuring().ifPresent(bench -> bench.drawStart = System.nanoTime()));
		WorldRenderEvents.AFTER_TRANSLUCENT.register(after, context -> measuring().ifPresent(bench -> bench.drawNanos += System.nanoTime() - bench.drawStart));
		WorldRenderEvents.START.register(context -> {
			if (SHADERS || running == null) {
				return;
			}
			if (QUERIES[0] == 0) {
				QUERIES[0] = GL15.glGenQueries();
				QUERIES[1] = GL15.glGenQueries();
			}
			frameCount++;
			int query = QUERIES[frameCount & 1];
			int previous = QUERIES[frameCount + 1 & 1];
			if (frameCount > 1 && running.measuring) {
				running.triangles += GL15.glGetQueryObjecti(previous, GL15.GL_QUERY_RESULT);
				running.triangleFrames++;
			}
			GL15.glBeginQuery(GL30.GL_PRIMITIVES_GENERATED, query);
			queryOpen = true;
		});
		WorldRenderEvents.END.register(context -> {
			if (queryOpen) {
				GL15.glEndQuery(GL30.GL_PRIMITIVES_GENERATED);
				queryOpen = false;
			}
			measuring().ifPresent(Bench::frame);
		});
	}

	private static Optional<Bench> measuring() {
		return running != null && running.measuring ? Optional.of(running) : Optional.empty();
	}

	/** One place, measured in several ways one after another. */
	private static final class Bench {
		final String name;
		final String ways;
		final boolean jump;
		final boolean pictures;
		int way = -1;
		int ticks;
		boolean measuring;
		boolean done;
		long tickStart;
		long drawStart;
		long lastFrame;
		int frames;
		long frameNanos;
		long worstFrame;
		long gameTickNanos;
		long modTickNanos;
		int measuredTicks;
		long drawNanos;
		long triangles;
		int triangleFrames;
		long particles;
		int mostParticles;

		Bench(String name, String ways, boolean jump, boolean pictures) {
			this.name = name;
			this.ways = ways;
			this.jump = jump;
			this.pictures = pictures;
		}

		void tick(Minecraft client) {
			if (done) {
				return;
			}
			if (way < 0) {
				next(client);
				return;
			}
			ticks++;
			int settle = way == 0 && jump ? SETTLE_AFTER_JUMP : SETTLE;
			if (!measuring && ticks >= settle) {
				measuring = true;
				ticks = 0;
				lastFrame = 0L;
				if (ways.charAt(way) == 'P') {
					Profile.start();
				}
				return;
			}
			if (measuring) {
				int count = Integer.parseInt(client.particleEngine.countParticles());
				particles += count;
				mostParticles = Math.max(mostParticles, count);
				if (frames >= FRAMES && ticks >= LEAST_TICKS || ticks >= MOST_TICKS) {
					report(client);
					next(client);
				}
			}
		}

		void frame() {
			long now = System.nanoTime();
			if (lastFrame != 0L) {
				long took = now - lastFrame;
				frames++;
				frameNanos += took;
				worstFrame = Math.max(worstFrame, took);
			}
			lastFrame = now;
		}

		private void report(Minecraft client) {
			char letter = ways.charAt(way);
			String wayName = switch (letter) {
				case 'P' -> "pretty";
				case 'L' -> "light";
				case 'O' -> "off";
				default -> "normal-speed";
			};
			MinecraftServer server = client.getSingleplayerServer();
			LivingSeasons.LOGGER.info(String.format(Locale.ROOT,
					"SMOKE %s %s: frame %.1f ms (worst %.0f) over %d frames, triangles %d, mod draws %.2f ms/frame, client tick game %.2f mod %.2f ms, "
							+ "particles %d (most %d, share %.2f), prints %d, server mod %.2f ms (worst %.1f), columns %.0f/tick at %.1f us, changes %.1f/tick, "
							+ "server tick %.1f ms%s, %s",
					name, wayName, frameNanos / 1.0E6 / Math.max(1, frames), worstFrame / 1.0E6, frames, triangles / Math.max(1, triangleFrames),
					drawNanos / 1.0E6 / Math.max(1, frames), gameTickNanos / 1.0E6 / Math.max(1, measuredTicks), modTickNanos / 1.0E6 / Math.max(1, measuredTicks),
					particles / Math.max(1, ticks), mostParticles, ParticleBudget.share(), ClientWeather.footprints(),
					Speed.averageMicros() / 1000.0, Speed.worstMicros() / 1000.0, Speed.columnsPerTick(), Speed.microsPerColumn(), Speed.changesPerTick(),
					server.getAverageTickTimeNanos() / 1.0E6, Speed.holdsBack() ? " held back" : "", client.levelRenderer.getSectionStatistics()));
			if (letter == 'P') {
				Profile.stop(name);
			}
			if (pictures && (letter == 'P' || letter == 'L')) {
				Screenshot.grab(client.gameDirectory, name.replace("55-speed-", "55-").replace("55-look-", "55-") + "-" + wayName + ".png",
						client.getMainRenderTarget(), message -> { });
			}
			Runtime runtime = Runtime.getRuntime();
			System.gc();
			System.gc();
			LivingSeasons.LOGGER.info("SMOKE {} {}: heap after collecting {} MB", name, wayName, (runtime.totalMemory() - runtime.freeMemory()) / 1_000_000L);
		}

		private void next(Minecraft client) {
			measuring = false;
			ticks = 0;
			frames = 0;
			frameNanos = 0L;
			worstFrame = 0L;
			gameTickNanos = 0L;
			modTickNanos = 0L;
			measuredTicks = 0;
			drawNanos = 0L;
			triangles = 0L;
			triangleFrames = 0;
			particles = 0L;
			mostParticles = 0;
			way++;
			if (way >= ways.length()) {
				look(client, 'P');
				client.options.framerateLimit().set(ownFrameLimit);
				client.options.enableVsync().set(ownVsync);
				done = true;
				running = null;
				return;
			}
			look(client, ways.charAt(way));
		}
	}

	/** P is everything as the player has it, L the light mode, O all looks off and N everything at normal speed. */
	private static void look(Minecraft client, char way) {
		LightMode.set(LightMode.PRETTY);
		for (Setting setting : Setting.all()) {
			if (OWN.containsKey(setting.name)) {
				double value = OWN.get(setting.name);
				if (way == 'O' && setting.page != Setting.Page.SOUNDS) {
					value = setting.isToggle() ? 0.0 : setting.name.equals("particles") ? setting.least : setting.name.endsWith("Detail") ? 16.0 : value;
				}
				LightMode.changeNow(setting, value);
			}
		}
		if (way == 'L') {
			LightMode.set(LightMode.LIGHT);
		}
		client.options.particles().set(way == 'O' ? ParticleStatus.MINIMAL : ParticleStatus.ALL);
		SeasonConfig.get().changeSpeed = way == 'N' ? 1.0 : 10.0;
	}

	private static void holdTornado(Minecraft client) {
		MinecraftServer server = client.getSingleplayerServer();
		server.execute(() -> {
			for (TornadoEntity tornado : server.overworld().getEntities(SeasonEntities.TORNADO, entity -> true)) {
				tornado.moveTo(valley.getX() + 4, Site.GROUND + 1, valley.getZ() - 16);
			}
		});
	}

	/** Lifts everybody with a tag above the river again, to fall into it once more. */
	private static void lift(Minecraft client, String tag, int height) {
		MinecraftServer server = client.getSingleplayerServer();
		server.execute(() -> {
			ServerLevel level = server.overworld();
			List<Entity> divers = level.getEntities((Entity) null, new AABB(valley).inflate(60.0), each -> each.getTags().contains(tag));
			for (int i = 0; i < divers.size(); i++) {
				divers.get(i).teleportTo(valley.getX() - 5 + i * 2 + 0.5, Site.GROUND + height, valley.getZ() - 14 + 0.5);
				divers.get(i).setDeltaMovement(Vec3.ZERO);
			}
		});
	}

	/** Animals walk across the snow and back, again and again. */
	private static void walk(Minecraft client, int step) {
		MinecraftServer server = client.getSingleplayerServer();
		double along = step / 120 % 2 == 0 ? 0.11 : -0.11;
		server.execute(() -> {
			for (Entity entity : server.overworld().getEntities((Entity) null, new AABB(valley).inflate(60.0), each -> each.getTags().contains("walker"))) {
				entity.setYRot(along > 0.0 ? -90.0F : 90.0F);
				entity.move(MoverType.SELF, new Vec3(along, -0.2, 0.0));
			}
		});
	}
}
