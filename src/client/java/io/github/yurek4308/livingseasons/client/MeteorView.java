package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.MeteorPayload;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A fireball that crosses the sky with a long burning tail, the flash where it ends, and the boom that comes later. */
final class MeteorView {
	private static final RenderType SMOKE = SkyRenderer.skyType("livingseasons_meteor_smoke", false);
	private static final RenderType FIRE = SkyRenderer.skyType("livingseasons_meteor_fire", true);

	/** How long the tail stays in the sky. */
	private static final int AFTERGLOW = 170;
	private static final int TAIL_PARTS = 46;
	/** How much of the way the burning part of the tail takes. */
	private static final float TAIL = 0.42F;
	private static final float SMOKE_TAIL = 0.95F;
	private static final int[] TAIL_COLOR = {0xFFFFF0, 0xFFE9A0, 0xFFB24A, 0xFF6A26, 0xB8324A, 0x5A2A78};
	private static final int SIDES = 18;
	private static final float SOUND_SPEED = 7.0F;

	private static final class Meteor {
		final MeteorPayload way;
		int age;
		int boom = -1;

		Meteor(MeteorPayload way) {
			this.way = way;
		}

		/** Where it was after a part of its way. */
		Vec3 at(float part) {
			return way.from().lerp(way.to(), part);
		}

		float part(float partialTick) {
			return (age + partialTick) / way.ticks();
		}
	}

	private static final List<Meteor> METEORS = new ArrayList<>();

	private MeteorView() {
	}

	static void reset() {
		METEORS.clear();
	}

	static void receive(Minecraft client, MeteorPayload payload) {
		if (client.player == null || METEORS.size() > 8) {
			return;
		}
		METEORS.add(new Meteor(payload));
		Wonders.play(client, SeasonSounds.METEOR, SoundSource.WEATHER, loudness(client, payload.to()), 1.0F);
	}

	private static float loudness(Minecraft client, Vec3 place) {
		return Mth.clamp(1.1F - (float) client.player.position().distanceTo(place) / 320.0F, 0.3F, 1.0F);
	}

	static void tick(Minecraft client, ClientLevel level) {
		for (Meteor meteor : METEORS) {
			meteor.age++;
			if (meteor.age < meteor.way.ticks()) {
				shed(level, meteor);
			} else if (meteor.age == meteor.way.ticks()) {
				level.setSkyFlashTime(5);
				meteor.boom = Math.round((float) client.player.position().distanceTo(meteor.way.to()) / SOUND_SPEED);
			}
			if (meteor.boom >= 0 && meteor.boom-- == 0) {
				Wonders.play(client, SeasonSounds.METEOR_IMPACT, SoundSource.WEATHER, loudness(client, meteor.way.to()), meteor.way.burnsUp() ? 1.25F : 1.0F);
			}
		}
		METEORS.removeIf(meteor -> meteor.age > meteor.way.ticks() + AFTERGLOW);
	}

	/** Glowing crumbs come off it. */
	private static void shed(ClientLevel level, Meteor meteor) {
		RandomSource random = level.getRandom();
		Vec3 head = meteor.at(meteor.part(0.0F));
		for (int i = 0; i < 3; i++) {
			level.addAlwaysVisibleParticle(i == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, true, head.x + random.nextGaussian() * 1.5, head.y + random.nextGaussian() * 1.5,
					head.z + random.nextGaussian() * 1.5, random.nextGaussian() * 0.05, 0.0, random.nextGaussian() * 0.05);
		}
	}

	static void render(Minecraft client, ClientLevel level, Vec3 camera, float partialTick) {
		if (METEORS.isEmpty()) {
			return;
		}
		// Farther away things are drawn nearer and smaller, so that they do not vanish behind the edge of the world.
		float farthest = Mth.clamp(client.options.getEffectiveRenderDistance() * 16 * 0.74F, 40.0F, 260.0F);
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		for (Meteor meteor : METEORS) {
			float part = meteor.part(partialTick);
			float over = Mth.clamp((meteor.age + partialTick - meteor.way.ticks()) / AFTERGLOW, 0.0F, 1.0F);
			float head = Math.min(part, 1.0F);
			VertexConsumer smoke = buffers.getBuffer(SMOKE);
			tail(smoke, meteor, camera, farthest, head, SMOKE_TAIL, true, 0.42F * (1.0F - over), over);
			buffers.endBatch(SMOKE);
			VertexConsumer fire = Glow.buffer(buffers, FIRE);
			float glow = part < 1.0F ? Math.min(1.0F, part * 6.0F) : Math.max(0.0F, 1.0F - over * 5.0F);
			if (glow > 0.0F) {
				tail(fire, meteor, camera, farthest, head, TAIL, false, glow, 0.0F);
				Vec3 at = meteor.at(head).subtract(camera);
				float flicker = 1.0F + 0.12F * Mth.sin((meteor.age + partialTick) * 1.9F);
				float flash = part < 1.0F ? 1.0F : 1.0F + 5.0F * (1.0F - over * 5.0F);
				ball(fire, at, farthest, 16.0F * flash * flicker, 0xFF8A34, 0.34F * glow);
				ball(fire, at, farthest, 7.0F * flash, 0xFFC860, 0.65F * glow);
				ball(fire, at, farthest, 3.2F * flash * flicker, 0xFFFFF4, glow);
			}
			Glow.end(buffers, FIRE);
		}
	}

	private static void tail(VertexConsumer buffer, Meteor meteor, Vec3 camera, float farthest, float head, float length, boolean smoke, float strength, float spread) {
		float reach = Math.min(length, head);
		for (int i = 0; i < TAIL_PARTS; i++) {
			float near = i / (float) TAIL_PARTS;
			float far = (i + 1) / (float) TAIL_PARTS;
			Vec3 a = wobble(meteor, head - near * reach, near, smoke).subtract(camera);
			Vec3 b = wobble(meteor, head - far * reach, far, smoke).subtract(camera);
			Vec3 across = a.cross(b);
			if (across.lengthSqr() < 1.0E-6) {
				continue;
			}
			across = across.normalize();
			float wideA = smoke ? 1.6F + 3.6F * near + 5.0F * spread : 4.4F * (1.0F - near) + 0.2F;
			float wideB = smoke ? 1.6F + 3.6F * far + 5.0F * spread : 4.4F * (1.0F - far) + 0.2F;
			float alphaA = strength * (smoke ? Math.min(1.0F, near * 8.0F) * (1.0F - near) : (1.0F - near) * (1.0F - near));
			float alphaB = strength * (smoke ? Math.min(1.0F, far * 8.0F) * (1.0F - far) : (1.0F - far) * (1.0F - far));
			int colorA = smoke ? 0x8A7A70 : color(near);
			int colorB = smoke ? 0x8A7A70 : color(far);
			// Bright in the middle and nothing at the edges.
			strip(buffer, a, b, across, wideA, wideB, colorA, colorB, alphaA, alphaB, farthest);
			strip(buffer, a, b, across.scale(-1.0), wideA, wideB, colorA, colorB, alphaA, alphaB, farthest);
		}
	}

	private static void strip(VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 across, float wideA, float wideB, int colorA, int colorB, float alphaA, float alphaB, float farthest) {
		SkyRenderer.vertex(buffer, closer(a, farthest), colorA, alphaA);
		SkyRenderer.vertex(buffer, closer(b, farthest), colorB, alphaB);
		SkyRenderer.vertex(buffer, closer(b.add(across.scale(wideB)), farthest), colorB, 0.0F);
		SkyRenderer.vertex(buffer, closer(a.add(across.scale(wideA)), farthest), colorA, 0.0F);
	}

	private static Vec3 wobble(Meteor meteor, float part, float behind, boolean smoke) {
		Vec3 at = meteor.at(part);
		float much = (smoke ? 3.5F : 0.8F) * behind;
		int step = Math.round(part * 90.0F);
		return at.add((Noise.at(step, 1, 5) - 0.5F) * much, (Noise.at(step, 2, 5) - 0.5F) * much, (Noise.at(step, 3, 5) - 0.5F) * much);
	}

	private static int color(float part) {
		float place = part * (TAIL_COLOR.length - 1);
		int index = Math.min((int) place, TAIL_COLOR.length - 2);
		float between = place - index;
		int from = TAIL_COLOR[index];
		int to = TAIL_COLOR[index + 1];
		return Mth.lerpInt(between, from >> 16 & 255, to >> 16 & 255) << 16 | Mth.lerpInt(between, from >> 8 & 255, to >> 8 & 255) << 8
				| Mth.lerpInt(between, from & 255, to & 255);
	}

	/** A round glow that faces the camera. */
	static void ball(VertexConsumer buffer, Vec3 at, float farthest, float radius, int color, float alpha) {
		Vec3 towards = at.normalize();
		Vec3 right = Math.abs(towards.y) > 0.98 ? new Vec3(1.0, 0.0, 0.0) : towards.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
		Vec3 up = right.cross(towards);
		Vec3 middle = closer(at, farthest);
		for (int side = 0; side < SIDES; side++) {
			float from = Mth.TWO_PI * side / SIDES;
			float to = Mth.TWO_PI * (side + 1) / SIDES;
			SkyRenderer.vertex(buffer, middle, color, alpha);
			SkyRenderer.vertex(buffer, closer(at.add(right.scale(Mth.cos(from) * radius)).add(up.scale(Mth.sin(from) * radius)), farthest), color, 0.0F);
			SkyRenderer.vertex(buffer, closer(at.add(right.scale(Mth.cos(to) * radius)).add(up.scale(Mth.sin(to) * radius)), farthest), color, 0.0F);
			SkyRenderer.vertex(buffer, middle, color, alpha);
		}
	}

	private static Vec3 closer(Vec3 point, float farthest) {
		double away = point.length();
		return away > farthest ? point.scale(farthest / away) : point;
	}
}
