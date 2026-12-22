package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.yurek4308.livingseasons.FireflyJarBlock;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Weather;
import io.github.yurek4308.livingseasons.Windows;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lamps, fires and lit windows that shine through mist and fog as soft glows, where the blocks around them are already
 * gone. The surroundings are searched a little each tick and only while it is misty.
 */
final class MistLights {
	/** Shown at most, the nearest first. */
	private static final int MOST = 96;
	private static final int REACH = 48;
	private static final int CHUNKS = 3;
	private static final int SECTIONS_UP = 2;
	/** Parts of the world that are looked into each tick. Nearly all of them hold no light, which is found out at once. */
	private static final int LOOKS_PER_TICK = 8;
	private static final int FAINTEST = 7;
	private static final int FAINTEST_WINDOW = 8;
	private static final int WARM = 0xFFB25E;
	private static final float[] RINGS = {0.0F, 0.14F, 0.4F, 1.0F};
	private static final float[] GLOW = {1.0F, 0.52F, 0.17F, 0.0F};
	private static final int CORNERS = 12;
	private static final RenderType TYPE = RenderType.create("livingseasons_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
			RenderType.CompositeState.builder()
					.setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
					.setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
					.setCullState(RenderStateShard.NO_CULL)
					.setWriteMaskState(RenderStateShard.COLOR_WRITE)
					.createCompositeState(false));

	/** @param power 1 for a lantern, less for a candle or a window */
	private record Light(Vec3 pos, int color, float power, boolean flickers) {
	}

	private static final Map<Long, List<Light>> FOUND = new HashMap<>();
	private static List<Light> shown = List.of();
	private static int step;

	private MistLights() {
	}

	static void reset() {
		FOUND.clear();
		shown = List.of();
		step = 0;
	}

	/** How many glows can be seen from here. */
	static int count() {
		return shown.size();
	}

	/** Mist of the morning or a foggy day. Both let lights through. */
	private static float mist(float partialTick) {
		float fog = SeasonClock.weather() == Weather.FOG ? ClientWeather.fog(partialTick) : 0.0F;
		return Math.max(fog * 0.85F, Math.min(1.0F, MistView.thickness() * 1.4F));
	}

	static void tick(ClientLevel level, BlockPos eye) {
		if (!SeasonConfig.get().lightsInMist || mist(1.0F) < 0.04F) {
			if (!FOUND.isEmpty()) {
				reset();
			}
			return;
		}
		int wide = CHUNKS * 2 + 1;
		int high = SECTIONS_UP * 2 + 1;
		int all = wide * wide * high;
		for (int i = 0; i < LOOKS_PER_TICK; i++) {
			int x = SectionPos.blockToSectionCoord(eye.getX()) + step % wide - CHUNKS;
			int z = SectionPos.blockToSectionCoord(eye.getZ()) + step / wide % wide - CHUNKS;
			int y = SectionPos.blockToSectionCoord(eye.getY()) + step / (wide * wide) - SECTIONS_UP;
			long key = SectionPos.asLong(x, y, z);
			List<Light> lights = search(level, x, y, z);
			if (lights.isEmpty()) {
				FOUND.remove(key);
			} else {
				FOUND.put(key, lights);
			}
			if (++step >= all) {
				step = 0;
				gather(eye);
				return;
			}
		}
		if (step % (wide * 2) < LOOKS_PER_TICK) {
			gather(eye);
		}
	}

	private static void gather(BlockPos eye) {
		Vec3 from = Vec3.atCenterOf(eye);
		List<Light> near = new ArrayList<>();
		FOUND.entrySet().removeIf(entry -> Math.abs(SectionPos.x(entry.getKey()) - SectionPos.blockToSectionCoord(eye.getX())) > CHUNKS + 1
				|| Math.abs(SectionPos.z(entry.getKey()) - SectionPos.blockToSectionCoord(eye.getZ())) > CHUNKS + 1);
		FOUND.values().forEach(near::addAll);
		near.sort(Comparator.comparingDouble(light -> light.pos.distanceToSqr(from)));
		shown = List.copyOf(near.subList(0, Math.min(MOST, near.size())));
	}

	private static List<Light> search(ClientLevel level, int sectionX, int sectionY, int sectionZ) {
		LevelChunk chunk = level.getChunkSource().getChunk(sectionX, sectionZ, false);
		int index = level.getSectionIndexFromSectionY(sectionY);
		if (chunk == null || index < 0 || index >= chunk.getSections().length) {
			return List.of();
		}
		LevelChunkSection section = chunk.getSection(index);
		if (section.hasOnlyAir() || !section.maybeHas(state -> state.getLightEmission() >= FAINTEST || Windows.isWindow(state))) {
			return List.of();
		}
		// Lights that stand close together become one.
		Map<BlockPos, Light> lights = new HashMap<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					BlockState state = section.getBlockState(x, y, z);
					if (state.isAir()) {
						continue;
					}
					pos.set((sectionX << 4) + x, (sectionY << 4) + y, (sectionZ << 4) + z);
					Light light = state.getLightEmission() >= FAINTEST ? lamp(state, pos) : Windows.isWindow(state) ? window(level, pos) : null;
					if (light != null) {
						lights.merge(new BlockPos(pos.getX() >> 1, pos.getY() >> 1, pos.getZ() >> 1), light, (one, other) -> one.power >= other.power
								? one : other);
					}
				}
			}
		}
		return List.copyOf(lights.values());
	}

	private static Light lamp(BlockState state, BlockPos pos) {
		Block block = state.getBlock();
		if (!state.getFluidState().isEmpty() && state.getFluidState().createLegacyBlock().is(block) || block == Blocks.MAGMA_BLOCK) {
			return null;
		}
		boolean fire = block instanceof CampfireBlock || block instanceof TorchBlock || block instanceof BaseFireBlock;
		float height = block instanceof CampfireBlock ? 0.6F : 0.5F;
		return new Light(new Vec3(pos.getX() + 0.5, pos.getY() + height, pos.getZ() + 0.5), colorOf(state),
				0.55F + 0.45F * state.getLightEmission() / 15.0F + (block instanceof CampfireBlock ? 0.25F : 0.0F), fire);
	}

	private static int colorOf(BlockState state) {
		Block block = state.getBlock();
		if (block instanceof FireflyJarBlock jar) {
			return jar.glow.color;
		}
		if (block == Blocks.SOUL_TORCH || block == Blocks.SOUL_WALL_TORCH || block == Blocks.SOUL_LANTERN || block == Blocks.SOUL_CAMPFIRE || block == Blocks.SOUL_FIRE) {
			return 0x5CDCF4;
		}
		if (block == Blocks.REDSTONE_TORCH || block == Blocks.REDSTONE_WALL_TORCH) {
			return 0xFF4428;
		}
		if (block == Blocks.SEA_LANTERN || block == Blocks.END_ROD || block == Blocks.BEACON || block == Blocks.CONDUIT) {
			return 0xD2F0FF;
		}
		if (block == Blocks.NETHER_PORTAL || block == Blocks.CRYING_OBSIDIAN || block == Blocks.RESPAWN_ANCHOR || block == Blocks.PEARLESCENT_FROGLIGHT) {
			return 0xC88CFF;
		}
		if (block == Blocks.VERDANT_FROGLIGHT) {
			return 0xB8F0A0;
		}
		return block instanceof CampfireBlock ? 0xFF9440 : WARM;
	}

	/** A window glows if it is bright behind it and open country before it. */
	private static Light window(ClientLevel level, BlockPos pos) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos outside = pos.relative(side);
			int lit = level.getBrightness(LightLayer.BLOCK, pos.relative(side.getOpposite()));
			if (lit >= FAINTEST_WINDOW && level.getBlockState(outside).isAir() && level.getBrightness(LightLayer.SKY, outside) >= 10
					&& level.getBrightness(LightLayer.SKY, pos.relative(side.getOpposite())) < 10) {
				return new Light(new Vec3(pos.getX() + 0.5 + side.getStepX() * 0.6, pos.getY() + 0.5, pos.getZ() + 0.5 + side.getStepZ() * 0.6),
						0xFFBE70, 0.35F + 0.35F * lit / 15.0F, false);
			}
		}
		return null;
	}

	static void render(Minecraft client, ClientLevel level, Camera camera, float partialTick) {
		float mist = mist(partialTick);
		if (shown.isEmpty() || mist <= 0.0F) {
			return;
		}
		// In bright daylight a lamp hardly shows.
		float daylight = Mth.clamp(Mth.cos(level.getSunAngle(partialTick)) * 2.0F, 0.0F, 1.0F);
		float strength = mist * (1.0F - 0.6F * daylight);
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		VertexConsumer buffer = Glow.buffer(buffers, TYPE);
		Vector3f left = camera.getLeftVector();
		Vector3f up = camera.getUpVector();
		float time = (level.getGameTime() % 24000L + partialTick) / 3.0F;
		for (Light light : shown) {
			Vec3 to = light.pos.subtract(camera.getPosition());
			float away = (float) to.length();
			float visible = (float) (Mth.smoothstep(Mth.clamp((away - 3.0F) / 11.0F, 0.0F, 1.0F)) * (1.0 - Mth.smoothstep(Mth.clamp((away - REACH * 0.7F) / (REACH * 0.3F), 0.0F, 1.0F))));
			if (visible <= 0.01F) {
				continue;
			}
			float flicker = light.flickers ? 0.88F + 0.12F * flicker(light.pos, time) : 1.0F;
			float size = (1.1F + 0.055F * away) * light.power * (0.96F + 0.04F * flicker);
			// Drawn a little nearer, so that the wall or the ground behind it does not cut it off.
			Vec3 at = to.scale(Math.max(0.2, (away - 0.7F - 0.4F * size) / away));
			glow(buffer, at, left, up, size, light.color, strength * visible * flicker * Math.min(1.0F, 0.35F + 0.65F * light.power));
		}
		// This shader fades with the fog, and that is just what a light in the mist must not do.
		float fogStart = RenderSystem.getShaderFogStart();
		float fogEnd = RenderSystem.getShaderFogEnd();
		RenderSystem.setShaderFogStart(REACH * 4.0F);
		RenderSystem.setShaderFogEnd(REACH * 5.0F);
		Glow.end(buffers, TYPE);
		RenderSystem.setShaderFogStart(fogStart);
		RenderSystem.setShaderFogEnd(fogEnd);
	}

	private static float flicker(Vec3 pos, float time) {
		int beat = Mth.floor(time);
		int seed = (int) (pos.x * 31.0 + pos.y * 17.0 + pos.z * 13.0);
		return Mth.lerp(time - beat, Noise.at(beat, seed, 7), Noise.at(beat + 1, seed, 7));
	}

	private static void glow(VertexConsumer buffer, Vec3 at, Vector3f left, Vector3f up, float size, int color, float strength) {
		for (int ring = 0; ring < RINGS.length - 1; ring++) {
			float inner = RINGS[ring] * size;
			float outer = RINGS[ring + 1] * size;
			int bright = alpha(GLOW[ring] * strength) | color(color, ring);
			int faint = alpha(GLOW[ring + 1] * strength) | color(color, ring + 1);
			for (int corner = 0; corner < CORNERS; corner++) {
				float from = corner * Mth.TWO_PI / CORNERS;
				float to = (corner + 1) * Mth.TWO_PI / CORNERS;
				point(buffer, at, left, up, inner, from, bright);
				point(buffer, at, left, up, outer, from, faint);
				point(buffer, at, left, up, outer, to, faint);
				point(buffer, at, left, up, inner, to, bright);
			}
		}
	}

	private static int alpha(float value) {
		return Math.round(Mth.clamp(value, 0.0F, 1.0F) * 255.0F) << 24;
	}

	/** The middle of a flame is nearly white. */
	private static int color(int color, int ring) {
		float white = ring == 0 ? 0.6F : ring == 1 ? 0.15F : 0.0F;
		int red = Math.round(Mth.lerp(white, color >> 16 & 255, 255.0F));
		int green = Math.round(Mth.lerp(white, color >> 8 & 255, 246.0F));
		int blue = Math.round(Mth.lerp(white, color & 255, 225.0F));
		return red << 16 | green << 8 | blue;
	}

	private static void point(VertexConsumer buffer, Vec3 at, Vector3f left, Vector3f up, float radius, float angle, int color) {
		float a = Mth.cos(angle) * radius;
		float b = Mth.sin(angle) * radius;
		buffer.addVertex((float) at.x + left.x() * a + up.x() * b, (float) at.y + left.y() * a + up.y() * b, (float) at.z + left.z() * a + up.z() * b).setColor(color);
	}
}
