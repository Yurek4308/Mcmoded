package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.BallLightningEntity;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The glow and the hum of ball lightning. Thin arcs jump out of it when it flares up. */
final class BallView {
	private static final RenderType CORE = SkyRenderer.skyType("livingseasons_ball_core", false);
	private static final RenderType GLOW = SkyRenderer.skyType("livingseasons_ball_glow", true);
	private static final float CENTER = 0.35F;
	private static final float RADIUS = 0.30F;
	private static final int ARCS = 7;
	private static final int JOINTS = 5;
	private static final float FARTHEST = 500.0F;

	private BallView() {
	}

	static void follow(Entity entity) {
		if (entity instanceof BallLightningEntity ball && SeasonConfig.get().weatherSounds) {
			Minecraft.getInstance().getSoundManager().play(new Hum(ball));
		}
	}

	static void render(Minecraft client, ClientLevel level, Vec3 camera, float partialTick) {
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof BallLightningEntity ball) {
				draw(buffers, ball, camera, partialTick);
			}
		}
	}

	private static void draw(MultiBufferSource.BufferSource buffers, BallLightningEntity ball, Vec3 camera, float partialTick) {
		Vec3 at = new Vec3(Mth.lerp(partialTick, ball.xOld, ball.getX()), Mth.lerp(partialTick, ball.yOld, ball.getY()) + CENTER, Mth.lerp(partialTick, ball.zOld, ball.getZ()))
				.subtract(camera);
		float flare = 0.5F + 0.5F * ball.flare(partialTick);
		float tremble = 1.0F + 0.06F * Mth.sin((ball.tickCount + partialTick) * 2.3F);
		float radius = RADIUS * ball.size(partialTick) * (0.8F + 0.35F * flare) * tremble;
		VertexConsumer core = Glow.buffer(buffers, CORE);
		MeteorView.ball(core, at, FARTHEST, radius * 1.9F, 0x8FC4FF, 0.75F);
		Glow.end(buffers, CORE);
		core = Glow.buffer(buffers, CORE);
		MeteorView.ball(core, at, FARTHEST, radius * 1.15F, 0xFFFFFF, 1.0F);
		Glow.end(buffers, CORE);
		VertexConsumer glow = Glow.buffer(buffers, GLOW);
		MeteorView.ball(glow, at, FARTHEST, radius * 7.5F, 0x3A62FF, 0.20F + 0.26F * flare);
		MeteorView.ball(glow, at, FARTHEST, radius * 3.6F, 0x9A7CFF, 0.40F + 0.35F * flare);
		MeteorView.ball(glow, at, FARTHEST, radius * 1.6F, 0xFFFFFF, 0.9F);
		// New arcs every other tick.
		RandomSource random = RandomSource.create(ball.getId() * 31L + ball.tickCount / 2);
		int arcs = 1 + Math.round((ARCS - 1) * flare);
		for (int i = 0; i < arcs; i++) {
			arc(glow, at, radius, random, 0.5F + 0.5F * flare);
		}
		Glow.end(buffers, GLOW);
	}

	private static void arc(VertexConsumer buffer, Vec3 at, float radius, RandomSource random, float strength) {
		Vec3 out = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
		double length = radius * (1.6 + 2.2 * random.nextDouble());
		Vec3 from = at.add(out.scale(radius * 0.6));
		for (int joint = 1; joint <= JOINTS; joint++) {
			Vec3 to = at.add(out.scale(radius * 0.6 + length * joint / JOINTS)).add(new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(radius * 0.28));
			Vec3 across = from.cross(to);
			if (across.lengthSqr() > 1.0E-6) {
				across = across.normalize().scale(0.016);
				float alpha = strength * (1.0F - (joint - 1) / (float) JOINTS);
				SkyRenderer.vertex(buffer, from.add(across), 0xE4ECFF, alpha);
				SkyRenderer.vertex(buffer, to.add(across), 0xB7A6FF, alpha * 0.8F);
				SkyRenderer.vertex(buffer, to.subtract(across), 0xB7A6FF, alpha * 0.8F);
				SkyRenderer.vertex(buffer, from.subtract(across), 0xE4ECFF, alpha);
			}
			from = to;
		}
	}

	private static final class Hum extends AbstractTickableSoundInstance {
		private final BallLightningEntity ball;

		Hum(BallLightningEntity ball) {
			super(SeasonSounds.BALL_LIGHTNING, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
			this.ball = ball;
			looping = true;
			delay = 0;
			volume = 0.0F;
			tick();
		}

		@Override
		public void tick() {
			if (ball.isRemoved()) {
				stop();
				return;
			}
			x = ball.getX();
			y = ball.getY();
			z = ball.getZ();
			float flare = ball.flare(0.0F);
			volume = ball.size(0.0F) * (0.55F + 0.2F * flare) * (float) SeasonConfig.get().weatherVolume;
			pitch = 1.0F + 0.12F * flare;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
