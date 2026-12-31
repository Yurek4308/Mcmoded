package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BrownBear;
import io.github.yurek4308.livingseasons.DayLength;
import io.github.yurek4308.livingseasons.Mosquitoes;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.WildLife;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the game window does for 1.13: the bear, the nest, midges, cranes, and a clock that keeps the length of the day. */
public final class WildLifeClient {
	private static final DayLength.Counter CLOCK = new DayLength.Counter();
	private static long before = -1L;
	private static float swarm;

	private WildLifeClient() {
	}

	/** How thick the midges are about the player now, for the photographs to tell. */
	public static float swarm() {
		return swarm;
	}

	static void init() {
		EntityRendererRegistry.register(WildLife.BROWN_BEAR, BrownBearRenderer::new);
		BlockRenderLayerMap.INSTANCE.putBlock(WildLife.NEST, RenderType.cutout());
		ParticleFactoryRegistry.getInstance().register(WildLife.MIDGE, MidgeParticle.Provider::new);
		ClientTickEvents.START_WORLD_TICK.register(level -> before = level.getDayTime());
		ClientTickEvents.END_WORLD_TICK.register(WildLifeClient::keepTime);
		ClientTickEvents.END_CLIENT_TICK.register(WildLifeClient::tick);
		WorldRenderEvents.AFTER_TRANSLUCENT.register(context ->
				Flocks.render(Minecraft.getInstance(), context.world(), context.camera(), context.tickCounter().getGameTimeDeltaPartialTick(false)));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			Flocks.reset();
			CLOCK.reset();
			swarm = 0.0F;
		}));
	}

	/** The game window moves its clock as the server does, so that the sun goes on smoothly between the server's words. */
	private static void keepTime(ClientLevel level) {
		long now = level.getDayTime();
		if (before < 0L || now != before + 1L || level.dimension() != Level.OVERWORLD || !level.tickRateManager().runsNormally()) {
			CLOCK.reset();
			return;
		}
		long moved = CLOCK.step(now, SeasonClock.year());
		if (moved != 0L) {
			level.setDayTime(now + moved);
		}
	}

	private static void tick(Minecraft client) {
		ClientLevel level = client.level;
		if (level == null || client.player == null || client.isPaused()) {
			return;
		}
		Vec3 eye = client.player.getEyePosition();
		Flocks.tick(client, level, eye);
		RandomSource random = level.getRandom();
		long now = level.getGameTime();
		if (now % 20L == 0L) {
			swarm = Mosquitoes.swarm(level, BlockPos.containing(eye));
			if (swarm > 0.0F && random.nextFloat() < swarm * 0.6F) {
				level.playLocalSound(eye.x + (random.nextDouble() - 0.5) * 1.5, eye.y + (random.nextDouble() - 0.3), eye.z + (random.nextDouble() - 0.5) * 1.5,
						SeasonSounds.MIDGES, SoundSource.AMBIENT, 0.3F + swarm * 0.3F, 0.9F + random.nextFloat() * 0.25F, false);
			}
		}
		if (swarm > 0.0F && now % 4L == 0L) {
			int specks = ParticleBudget.of(Math.round(swarm * 5.0F), random);
			for (int i = 0; i < specks; i++) {
				// Not right in front of the eyes, where a speck would look like a blot, but in a cloud around.
				double angle = random.nextDouble() * Math.PI * 2.0;
				double away = 1.6 + random.nextDouble() * 2.4;
				level.addParticle(WildLife.MIDGE, eye.x + Math.cos(angle) * away, eye.y - 0.6 + random.nextDouble() * 1.6,
						eye.z + Math.sin(angle) * away, 0.0, 0.0, 0.0);
			}
		}
		// A bear asleep in its den breathes out a little cloud now and then.
		if (now % 40L == 7L) {
			for (BrownBear bear : level.getEntitiesOfClass(BrownBear.class, new AABB(BlockPos.containing(eye)).inflate(24.0), BrownBear::isHibernating)) {
				Vec3 nose = bear.position().add(Vec3.directionFromRotation(0.0F, bear.yBodyRot).scale(1.3)).add(0.0, 0.55, 0.0);
				level.addParticle(ParticleTypes.WHITE_SMOKE, nose.x, nose.y, nose.z, 0.0, 0.015, 0.0);
			}
		}
	}
}
