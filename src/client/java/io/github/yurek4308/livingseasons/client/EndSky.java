package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.EndTime;
import io.github.yurek4308.livingseasons.FallingStarEntity;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.WonderBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The sky of the End: veils of light and streaks in a star storm, stars that really come down, and petals of the chorus trees. */
final class EndSky {
	private static final RenderType GLOW = SkyRenderer.skyType("livingseasons_star_glow", true);
	private static final int[] VEIL = {0xB99CFF, 0x8F7BFF, 0x5FA8FF, 0x58E0E8, 0xC060F0};
	private static final int[] STREAK_COLORS = {0xF4F2FF, 0xC9D8FF, 0xE3C4FF, 0xFFE9BC};
	private static final int STREAKS = 70;
	private static final int STREAK_PARTS = 9;
	private static final int SPARKS = 150;
	private static final int TRAIL_PARTS = 14;
	private static final double TRAIL_TICKS = 13.0;
	private static final int PETALS = 7;
	private static final int LOOK_REACH = 30;
	private static final int TREE_HEIGHT = 26;
	private static final int MOST_BRANCHES = 900;

	/** Branches and flowers of the chorus trees around. */
	private static final List<BlockPos> GROVE = new ArrayList<>();
	private static int slice;

	private EndSky() {
	}

	static void reset() {
		GROVE.clear();
	}

	static void tick(Minecraft client, ClientLevel level) {
		float bloom = EndTime.isHere(level) ? EndTime.bloom() : 0.0F;
		if (bloom <= 0.0F) {
			return;
		}
		look(level, client.gameRenderer.getMainCamera().getBlockPosition());
		RandomSource random = level.getRandom();
		for (int i = 0; i < PETALS && !GROVE.isEmpty(); i++) {
			BlockPos pos = GROVE.get(random.nextInt(GROVE.size()));
			BlockState state = level.getBlockState(pos);
			boolean flower = state.is(Blocks.CHORUS_FLOWER);
			if (!flower && !state.is(Blocks.CHORUS_PLANT) || random.nextFloat() > bloom) {
				continue;
			}
			double x = pos.getX() - 0.2 + 1.4 * random.nextDouble();
			double y = pos.getY() + random.nextDouble();
			double z = pos.getZ() - 0.2 + 1.4 * random.nextDouble();
			if (flower || random.nextInt(3) == 0) {
				level.addParticle(WonderBlocks.SPORE_PARTICLE, x, y, z, flower ? 0xF08CFF : 0xB060E0, 0.0, 0.0);
			}
			if (flower || random.nextInt(4) == 0) {
				level.addParticle(WonderBlocks.CHORUS_PARTICLE, x, y, z, 0.0, 0.0, 0.0);
			}
		}
	}

	/** Looks for chorus trees one slice of the surroundings at a time, and remembers where they are. */
	private static void look(ClientLevel level, BlockPos eye) {
		slice = (slice + 1) % (LOOK_REACH * 2 + 1);
		int x = eye.getX() + slice - LOOK_REACH;
		GROVE.removeIf(pos -> pos.getX() == x || !pos.closerThan(eye, LOOK_REACH * 2.0));
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int z = -LOOK_REACH; z <= LOOK_REACH; z++) {
			int top = Math.min(level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, eye.getZ() + z), eye.getY() + LOOK_REACH);
			for (int y = top - 1; y > top - TREE_HEIGHT && GROVE.size() < MOST_BRANCHES; y--) {
				BlockState state = level.getBlockState(pos.set(x, y, eye.getZ() + z));
				if (state.is(Blocks.CHORUS_FLOWER) || state.is(Blocks.CHORUS_PLANT)) {
					GROVE.add(pos.immutable());
				} else if (state.is(Blocks.END_STONE)) {
					break;
				}
			}
		}
	}

	static void render(Minecraft client, ClientLevel level, Vec3 camera, float partialTick) {
		float storm = EndTime.isHere(level) ? Happening.STAR_STORM.strength(level, partialTick) : 0.0F;
		float distance = Mth.clamp(client.options.getEffectiveRenderDistance() * 16 * 0.74F, 40.0F, 260.0F);
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		VertexConsumer glow = Glow.buffer(buffers, GLOW);
		if (storm > 0.0F) {
			float time = level.getGameTime() % 240000L + partialTick;
			SkyRenderer.drawAurora(glow, VEIL, 1.0F, time / 14.0F, distance, 0.62F * storm);
			SkyRenderer.drawAurora(glow, VEIL, -1.0F, time / 14.0F + 400.0F, distance, 0.62F * storm);
			sparkle(glow, time, distance, storm);
			for (int i = 0; i < STREAKS; i++) {
				streak(glow, i, time, distance * 1.04F, storm);
			}
		}
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof FallingStarEntity star) {
				star(glow, star, camera, distance, partialTick);
			}
		}
		Glow.end(buffers, GLOW);
	}

	/** Small lights that come and go all over the sky. */
	private static void sparkle(VertexConsumer buffer, float time, float distance, float strength) {
		for (int i = 0; i < SPARKS; i++) {
			float light = Mth.sin(time * (0.03F + 0.07F * Noise.at(i, 4, 8)) + i * 2.4F);
			if (light <= 0.0F) {
				continue;
			}
			Vec3 at = SkyRenderer.onSky(Mth.TWO_PI * Noise.at(i, 1, 8), -0.5F + 1.9F * Noise.at(i, 2, 8), distance);
			Vec3 across = at.cross(new Vec3(0.0, 1.0, 0.0)).normalize().scale(distance * (0.0016 + 0.0022 * Noise.at(i, 3, 8)));
			Vec3 up = across.cross(at).normalize().scale(across.length());
			int color = STREAK_COLORS[i % STREAK_COLORS.length];
			SkyRenderer.vertex(buffer, at.add(across).add(up), color, light * strength);
			SkyRenderer.vertex(buffer, at.add(across).subtract(up), color, light * strength);
			SkyRenderer.vertex(buffer, at.subtract(across).subtract(up), color, light * strength);
			SkyRenderer.vertex(buffer, at.subtract(across).add(up), color, light * strength);
		}
	}

	/** A far star that falls behind the edge of the world. They all come from the same corner of the sky. */
	private static void streak(VertexConsumer buffer, int lane, float time, float distance, float strength) {
		float period = 60.0F + 70.0F * Noise.at(lane, 1, 9);
		int number = (int) (time / period + lane * 0.37F);
		float now = (time / period + lane * 0.37F - number) * period;
		float life = 20.0F + 16.0F * Noise.at(lane, number, 9);
		if (now > life) {
			return;
		}
		float head = now / life;
		float azimuth = Mth.TWO_PI * Noise.at(lane, number, 10);
		float height = 0.62F + 0.75F * Noise.at(lane, number, 11);
		float fall = 0.55F + 0.25F * Noise.at(lane, number, 12);
		float drift = 0.30F * Mth.sin(azimuth);
		float bright = strength * Math.min(1.0F, Mth.sin(Mth.PI * head) * 1.5F);
		int color = STREAK_COLORS[Math.floorMod(lane + number, STREAK_COLORS.length)];
		for (int i = 0; i < STREAK_PARTS; i++) {
			float a = head - i * 0.042F;
			float b = head - (i + 1) * 0.042F;
			Vec3 from = SkyRenderer.onSky(azimuth + drift * a, height - fall * a, distance);
			Vec3 to = SkyRenderer.onSky(azimuth + drift * b, height - fall * b, distance);
			float near = 1.0F - i / (float) STREAK_PARTS;
			float far = 1.0F - (i + 1) / (float) STREAK_PARTS;
			ribbon(buffer, from, to, distance * 0.0055F * near, distance * 0.0055F * far, color, bright * near, bright * far);
		}
	}

	private static void star(VertexConsumer buffer, FallingStarEntity star, Vec3 camera, float farthest, float partialTick) {
		Vec3 way = star.getDeltaMovement();
		Vec3 head = new Vec3(Mth.lerp(partialTick, star.xOld, star.getX()), Mth.lerp(partialTick, star.yOld, star.getY()), Mth.lerp(partialTick, star.zOld, star.getZ()))
				.subtract(camera);
		float born = Math.min(1.0F, (star.tickCount + partialTick) / 8.0F);
		for (int i = 0; i < TRAIL_PARTS; i++) {
			float near = i / (float) TRAIL_PARTS;
			float far = (i + 1) / (float) TRAIL_PARTS;
			Vec3 from = head.subtract(way.scale(TRAIL_TICKS * near * born));
			Vec3 to = head.subtract(way.scale(TRAIL_TICKS * far * born));
			ribbon(buffer, from, to, 0.75F * (1.0F - near), 0.75F * (1.0F - far), near < 0.35F ? 0xFFFFFF : 0xA9B8FF, 0.9F * (1.0F - near) * born, 0.9F * (1.0F - far) * born);
		}
		MeteorView.ball(buffer, head, farthest, 3.4F, 0x9FB0FF, 0.45F * born);
		MeteorView.ball(buffer, head, farthest, 1.1F, 0xFFFFFF, born);
	}

	/** Bright along the middle, nothing at its edges. */
	private static void ribbon(VertexConsumer buffer, Vec3 from, Vec3 to, float wideFrom, float wideTo, int color, float alphaFrom, float alphaTo) {
		Vec3 across = from.cross(to);
		if (across.lengthSqr() < 1.0E-6) {
			return;
		}
		across = across.normalize();
		for (int side = -1; side <= 1; side += 2) {
			SkyRenderer.vertex(buffer, from, color, alphaFrom);
			SkyRenderer.vertex(buffer, to, color, alphaTo);
			SkyRenderer.vertex(buffer, to.add(across.scale(wideTo * side)), color, 0.0F);
			SkyRenderer.vertex(buffer, from.add(across.scale(wideFrom * side)), color, 0.0F);
		}
	}
}
