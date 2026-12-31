package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/**
 * Light pillars: on a still night of hard frost, flat ice crystals hang in the air and catch the light of lamps and fires, so that
 * above each bright light in the distance stands a tall faint column of its colour. The lights are looked for every few seconds,
 * only while such a night lasts; most parts of the world have none, which is found out at once.
 */
public final class LightPillars {
	private static final RenderType PILLAR = SkyRenderer.skyType("livingseasons_light_pillar", true);
	private static final int CHUNKS = 7;
	private static final int SECTIONS = 2;
	private static final int LOOK_EVERY = 100;
	private static final int MOST = 40;
	/** Nearer than this the column cannot be seen as one; it stands over far lights. */
	private static final double NEAREST = 14.0;
	private static final double FARTHEST = 120.0;
	private static final List<Light> LIGHTS = new ArrayList<>();
	private static float strength;
	private static float previous;

	private record Light(BlockPos pos, int color) {
	}

	private LightPillars() {
	}

	static void reset() {
		LIGHTS.clear();
		strength = 0.0F;
		previous = 0.0F;
	}

	/** How many pillars stand now, for the photographs to tell. */
	public static int standing() {
		return strength > 0.05F ? LIGHTS.size() : 0;
	}

	/** Below eight degrees of frost, at night, in calm clear air. */
	static float wanted(ClientLevel level, BlockPos eye) {
		if (!SeasonConfig.get().lightPillars || !SeasonClock.isRunning() || SeasonClock.weather().wet || SeasonClock.cloudiness() > 0.4F
				|| SeasonClock.windStrength() > 0.3F || level.getStarBrightness(1.0F) < 0.25F) {
			return 0.0F;
		}
		return Mth.clamp((-8.0F - Climate.outdoorTemperature(level, eye)) / 8.0F, 0.0F, 1.0F);
	}

	static void tick(ClientLevel level, BlockPos eye) {
		previous = strength;
		float wanted = wanted(level, eye);
		strength = Mth.approach(strength, wanted, 0.01F);
		if (strength <= 0.0F && wanted <= 0.0F) {
			LIGHTS.clear();
			return;
		}
		if (level.getGameTime() % LOOK_EVERY == 0L || LIGHTS.isEmpty() && level.getGameTime() % 20L == 0L) {
			search(level, eye);
		}
	}

	private static boolean bright(BlockState state) {
		return state.getLightEmission() >= 13 && !state.is(Blocks.LAVA) && !state.is(Blocks.FIRE) && !state.is(Blocks.SOUL_FIRE);
	}

	private static int colorOf(BlockState state) {
		if (state.is(Blocks.SOUL_LANTERN) || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH) || state.is(Blocks.SOUL_CAMPFIRE)) {
			return 0x9CE4FF;
		}
		if (state.is(Blocks.SEA_LANTERN) || state.is(Blocks.BEACON) || state.is(Blocks.END_ROD)) {
			return 0xE4F0FF;
		}
		if (state.is(BlockTags.CAMPFIRES) || state.is(Blocks.FURNACE) || state.is(Blocks.SMOKER)) {
			return 0xFFB060;
		}
		return 0xFFD49A;
	}

	private static void search(ClientLevel level, BlockPos eye) {
		// One light to each patch of ground eight blocks across: a lit village makes a row of columns, not a wall.
		Map<Long, Light> found = new HashMap<>();
		int eyeX = SectionPos.blockToSectionCoord(eye.getX());
		int eyeY = SectionPos.blockToSectionCoord(eye.getY());
		int eyeZ = SectionPos.blockToSectionCoord(eye.getZ());
		for (int cx = eyeX - CHUNKS; cx <= eyeX + CHUNKS; cx++) {
			for (int cz = eyeZ - CHUNKS; cz <= eyeZ + CHUNKS; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
				if (chunk == null) {
					continue;
				}
				for (int cy = eyeY - SECTIONS; cy <= eyeY + SECTIONS + 1; cy++) {
					int index = level.getSectionIndexFromSectionY(cy);
					if (index < 0 || index >= chunk.getSections().length) {
						continue;
					}
					LevelChunkSection section = chunk.getSection(index);
					if (section.hasOnlyAir() || !section.maybeHas(LightPillars::bright)) {
						continue;
					}
					for (int y = 0; y < 16; y++) {
						for (int z = 0; z < 16; z++) {
							for (int x = 0; x < 16; x++) {
								BlockState state = section.getBlockState(x, y, z);
								if (!bright(state)) {
									continue;
								}
								BlockPos pos = new BlockPos(SectionPos.sectionToBlockCoord(cx) + x, SectionPos.sectionToBlockCoord(cy) + y, SectionPos.sectionToBlockCoord(cz) + z);
								double away = Math.sqrt(pos.distSqr(eye));
								if (away < NEAREST || away > FARTHEST || !level.canSeeSky(pos.above())) {
									continue;
								}
								found.putIfAbsent(BlockPos.asLong(pos.getX() >> 3, 0, pos.getZ() >> 3), new Light(pos, colorOf(state)));
							}
						}
					}
				}
			}
		}
		LIGHTS.clear();
		LIGHTS.addAll(found.values());
		LIGHTS.sort(Comparator.comparingDouble(light -> light.pos.distSqr(eye)));
		if (LIGHTS.size() > MOST) {
			LIGHTS.subList(MOST, LIGHTS.size()).clear();
		}
	}

	/** Called while the world is drawn. */
	static void render(MultiBufferSource.BufferSource buffers, Vec3 camera, float partialTick, float clear) {
		float shown = Mth.lerp(partialTick, previous, strength) * clear * (ShaderSupport.isActive() ? 0.75F : 1.0F);
		if (shown <= 0.01F || LIGHTS.isEmpty()) {
			return;
		}
		VertexConsumer out = Glow.buffer(buffers, PILLAR);
		for (Light light : LIGHTS) {
			double dx = light.pos.getX() + 0.5 - camera.x;
			double dz = light.pos.getZ() + 0.5 - camera.z;
			double away = Math.sqrt(dx * dx + dz * dz);
			if (away < NEAREST) {
				continue;
			}
			// Fades in with distance, and out again towards the edge of the view.
			float fade = (float) (Mth.clamp((away - NEAREST) / 16.0, 0.0, 1.0) * Mth.clamp((FARTHEST - away) / 30.0, 0.0, 1.0));
			float alpha = shown * fade * 0.42F;
			if (alpha < 0.01F) {
				continue;
			}
			// Across, at right angles to the line of sight; wider far away so that it keeps its look.
			double width = 0.45 + away * 0.012;
			double rx = -dz / away * width;
			double rz = dx / away * width;
			double bottom = light.pos.getY() + 1.5 - camera.y;
			double height = 22.0 + away * 0.28;
			double[] at = {0.0, 0.18, 0.55, 1.0};
			float[] bright = {0.0F, 1.0F, 0.55F, 0.0F};
			for (int i = 0; i < at.length - 1; i++) {
				double y0 = bottom + at[i] * height;
				double y1 = bottom + at[i + 1] * height;
				float a0 = alpha * bright[i];
				float a1 = alpha * bright[i + 1];
				// Two halves, bright along the middle and nothing at the edges.
				corner(out, dx - rx, y0, dz - rz, light.color, 0.0F);
				corner(out, dx, y0, dz, light.color, a0);
				corner(out, dx, y1, dz, light.color, a1);
				corner(out, dx - rx, y1, dz - rz, light.color, 0.0F);
				corner(out, dx, y0, dz, light.color, a0);
				corner(out, dx + rx, y0, dz + rz, light.color, 0.0F);
				corner(out, dx + rx, y1, dz + rz, light.color, 0.0F);
				corner(out, dx, y1, dz, light.color, a1);
			}
		}
		Glow.end(buffers, PILLAR);
	}

	private static void corner(VertexConsumer out, double x, double y, double z, int color, float alpha) {
		SkyRenderer.vertex(out, new Vec3(x, y, z), color, alpha);
	}
}
