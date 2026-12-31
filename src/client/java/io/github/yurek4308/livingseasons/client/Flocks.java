package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Cranes on their way: in autumn a wedge of them crosses the sky to the south, calling, and in spring they come back north.
 * They are only drawn, high up, and fly over and away.
 */
public final class Flocks {
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/environment/crane.png");
	private static final RenderType TYPE = Overlays.type(TEXTURE);
	private static final int FRAMES = 4;
	/** Blocks a second, and how far off a flock starts and is gone again. */
	private static final double SPEED = 0.4;
	private static final double FAR = 150.0;
	/** Bigger than life, so that they show from far below. */
	private static final float WINGSPAN = 3.0F;
	private static final float LENGTH = 2.0F;

	/** A wedge of birds flying straight on. */
	private record Flock(Vec3 start, Vec3 heading, int birds, long born, float seed) {
		Vec3 leader(long now, float partialTick) {
			return start.add(heading.scale(SPEED * (now - born + partialTick)));
		}

		boolean isGone(long now) {
			return SPEED * (now - born) > FAR * 2.0;
		}
	}

	private static final List<Flock> FLYING = new ArrayList<>();
	private static int calls;

	private Flocks() {
	}

	static void reset() {
		FLYING.clear();
		calls = 0;
	}

	/** How many flocks are in the sky, for the photographs to tell. */
	public static int flying() {
		return FLYING.size();
	}

	/** Autumn, when they leave, or spring, when they come back. */
	public static boolean isMigrating(float year) {
		return year >= 2.15F && year < 2.9F || year >= 0.1F && year < 0.75F;
	}

	static void tick(Minecraft client, ClientLevel level, Vec3 eye) {
		long now = level.getGameTime();
		FLYING.removeIf(flock -> flock.isGone(now));
		if (!SeasonConfig.get().migratingBirds || !SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD) {
			FLYING.clear();
			return;
		}
		RandomSource random = level.getRandom();
		float year = SeasonClock.year();
		boolean day = level.getDayTime() % 24000L < 12000L;
		if (FLYING.isEmpty() && day && isMigrating(year) && !level.isRaining() && now % 20L == 0L && random.nextInt(90) == 0) {
			send(eye, year, now, random);
		}
		// Their calls carry far.
		for (Flock flock : FLYING) {
			Vec3 at = flock.leader(now, 0.0F);
			if (at.distanceTo(eye) < 110.0 && ++calls % 70 == 0) {
				level.playLocalSound(at.x, at.y, at.z, SeasonSounds.CRANES, SoundSource.AMBIENT, 4.0F, 0.9F + random.nextFloat() * 0.2F, false);
			}
		}
	}

	/** A flock that is right overhead now, for the photographs. */
	public static void sendOverhead(Vec3 eye, float year, long now, RandomSource random) {
		send(eye, year, now - Math.round(FAR / SPEED) + 30L, random);
	}

	/** A flock that will pass over this place, south in autumn and north in spring. */
	public static void send(Vec3 eye, float year, long now, RandomSource random) {
		boolean autumn = year >= 2.0F;
		double angle = (autumn ? 0.0 : Math.PI) + (random.nextDouble() - 0.5) * 0.9;
		Vec3 heading = new Vec3(-Math.sin(angle), 0.0, Math.cos(angle));
		Vec3 side = new Vec3(-heading.z, 0.0, heading.x);
		double height = Math.max(eye.y + 38.0, 110.0) + random.nextDouble() * 15.0;
		Vec3 start = new Vec3(eye.x, height, eye.z).subtract(heading.scale(FAR)).add(side.scale((random.nextDouble() - 0.5) * 60.0));
		FLYING.add(new Flock(start, heading, 9 + random.nextInt(9), now, random.nextFloat() * 100.0F));
	}

	static void render(Minecraft client, ClientLevel level, Camera camera, float partialTick) {
		if (FLYING.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		Vec3 eye = camera.getPosition();
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		VertexConsumer buffer = buffers.getBuffer(TYPE);
		float time = now + partialTick;
		int light = LightTexture.pack(0, 15);
		for (Flock flock : FLYING) {
			Vec3 leader = flock.leader(now, partialTick);
			Vec3 side = new Vec3(-flock.heading.z, 0.0, flock.heading.x);
			for (int i = 0; i < flock.birds; i++) {
				// The leader at the point, the others in two lines behind it, one a little out of step with the next.
				int rank = (i + 1) / 2;
				int wing = i == 0 ? 0 : i % 2 == 0 ? 1 : -1;
				float wobble = Mth.sin(time * 0.05F + i * 1.7F + flock.seed);
				Vec3 at = leader.subtract(flock.heading.scale(rank * 3.2)).add(side.scale(wing * rank * 2.9 + wobble * 0.3))
						.add(0.0, Mth.sin(time * 0.03F + i) * 0.3, 0.0);
				int frame = Mth.floor(time * 0.18F + i * 0.7F + flock.seed) % FRAMES;
				bird(buffer, at.subtract(eye), flock.heading, side, frame, light);
			}
		}
		buffers.endBatch(TYPE);
	}

	/** A bird seen from below: a picture lying flat, its head the way it flies. */
	private static void bird(VertexConsumer buffer, Vec3 at, Vec3 heading, Vec3 side, int frame, int light) {
		float v0 = frame / (float) FRAMES;
		float v1 = (frame + 1) / (float) FRAMES;
		Vec3 front = heading.scale(LENGTH * 0.5);
		Vec3 span = side.scale(WINGSPAN * 0.5);
		corner(buffer, at.subtract(front).subtract(span), 0.0F, v0, light);
		corner(buffer, at.add(front).subtract(span), 1.0F, v0, light);
		corner(buffer, at.add(front).add(span), 1.0F, v1, light);
		corner(buffer, at.subtract(front).add(span), 0.0F, v1, light);
	}

	private static void corner(VertexConsumer buffer, Vec3 at, float u, float v, int light) {
		buffer.addVertex((float) at.x, (float) at.y, (float) at.z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light).setNormal(0.0F, 1.0F, 0.0F);
	}
}
