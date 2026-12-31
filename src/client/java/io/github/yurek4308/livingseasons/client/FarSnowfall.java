package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.SeasonConfig;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Falling snow and rain beyond the blocks the game draws them in, as far as 64 blocks. Near the edge every column of
 * blocks gets its own curtain, as in the game; further off a curtain stands for two by two and then four by four columns,
 * with bigger flakes, so that it costs little. The curtains fade out towards the end of the reach, the way the game's own
 * fade towards their edge.
 */
public final class FarSnowfall {
	/** The game's own pictures of falling snow and rain, used as they are. */
	private static final ResourceLocation SNOW = ResourceLocation.withDefaultNamespace("textures/environment/snow.png");
	private static final ResourceLocation RAIN = ResourceLocation.withDefaultNamespace("textures/environment/rain.png");
	private static final RenderType SNOW_TYPE = Overlays.type(SNOW);
	private static final RenderType RAIN_TYPE = Overlays.type(RAIN);
	private static final int NONE = 0;
	private static final int SNOWING = 1;
	private static final int RAINING = 2;
	/** How far below and above the eye the curtains reach. */
	private static final int DOWN = 40;
	private static final int UP = 36;
	/** Up to these distances curtains stand for one, two and four columns. */
	private static final float ONE = 24.0F;
	private static final float TWO = 40.0F;
	/** Columns found out again each frame. The rest are remembered. */
	private static final int LOOKS_PER_FRAME = 320;
	/** How long what was found out about a column holds. */
	private static final int FRESH = 100;

	/** What falls on a column, where its ground is, and how light it is there. */
	private record Column(int ground, int light, int kind, long when) {
	}

	private static final Long2ObjectOpenHashMap<Column> COLUMNS = new Long2ObjectOpenHashMap<>();
	private static ClientLevel seen;
	private static int drawn;

	private FarSnowfall() {
	}

	static void reset() {
		COLUMNS.clear();
		seen = null;
		drawn = 0;
	}

	/** How many curtains were drawn in the last frame, for the photographs to tell. */
	public static int drawn() {
		return drawn;
	}

	/** How far out falling snow is drawn now. */
	public static int reach(Minecraft client) {
		return Math.min(Math.clamp(SeasonConfig.get().snowfallDistance, 5, 64), client.options.getEffectiveRenderDistance() * 16);
	}

	/** Where the game's own snow ends: 5 blocks with fast graphics, and with fancy ones as far as it can go, 15. */
	private static int near(int reach) {
		return Minecraft.useFancyGraphics() ? Math.min(reach, 15) : 5;
	}

	static void render(Minecraft client, ClientLevel level, Camera camera, float partialTick) {
		drawn = 0;
		if (seen != level) {
			COLUMNS.clear();
			seen = level;
		}
		float rain = level.getRainLevel(partialTick);
		int reach = reach(client);
		int near = near(reach);
		if (rain <= 0.0F || reach <= near + 1) {
			return;
		}
		Vec3 eye = camera.getPosition();
		int eyeX = Mth.floor(eye.x);
		int eyeY = Mth.floor(eye.y);
		int eyeZ = Mth.floor(eye.z);
		long now = level.getGameTime();
		if (now % 200L == 0L) {
			COLUMNS.long2ObjectEntrySet().removeIf(entry -> Math.abs(BlockPos.getX(entry.getLongKey()) - eyeX) > reach + 16
					|| Math.abs(BlockPos.getZ(entry.getLongKey()) - eyeZ) > reach + 16);
		}
		float time = (float) (now % 240000L) + partialTick;
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		int[] looks = {LOOKS_PER_FRAME};
		// Snow first and then rain: the two share one buffer, which can be filled with one kind at a time only.
		for (int kind = SNOWING; kind <= RAINING; kind++) {
			RenderType type = kind == SNOWING ? SNOW_TYPE : RAIN_TYPE;
			VertexConsumer buffer = null;
			for (int size = 1; size <= 4; size *= 2) {
				buffer = ring(buffers, buffer, type, kind, size, level, eye, eyeX, eyeY, eyeZ, near, reach, rain, time, now, looks);
			}
			if (buffer != null) {
				buffers.endBatch(type);
			}
		}
	}

	/** The curtains of one kind, of one size, in the ring of the reach where they stand for that many columns. */
	private static VertexConsumer ring(MultiBufferSource.BufferSource buffers, VertexConsumer buffer, RenderType type, int kind, int size, ClientLevel level,
			Vec3 eye, int eyeX, int eyeY, int eyeZ, int near, int reach, float rain, float time, long now, int[] looks) {
		float from = size == 1 ? near : size == 2 ? ONE : TWO;
		float to = size == 1 ? ONE : size == 2 ? TWO : reach;
		if (from >= reach) {
			return buffer;
		}
		to = Math.min(to, reach);
		int span = Mth.ceil(to) + size;
		int startX = Math.floorDiv(eyeX - span, size) * size;
		int startZ = Math.floorDiv(eyeZ - span, size) * size;
		for (int z = startZ; z <= eyeZ + span; z += size) {
			for (int x = startX; x <= eyeX + span; x += size) {
				// The game draws a square around the eye. Curtains of single columns begin outside it.
				if (size == 1 && Math.abs(x - eyeX) <= near && Math.abs(z - eyeZ) <= near) {
					continue;
				}
				double middleX = x + size * 0.5;
				double middleZ = z + size * 0.5;
				double awayX = middleX - eye.x;
				double awayZ = middleZ - eye.z;
				float away = (float) Math.sqrt(awayX * awayX + awayZ * awayZ);
				if (away < from || away >= to || away < near) {
					continue;
				}
				Column column = column(level, x, z, size, eyeY, now, looks);
				if (column == null || column.kind != kind) {
					continue;
				}
				int bottom = Math.max(column.ground, eyeY - DOWN);
				int top = Math.max(bottom, eyeY + UP);
				if (bottom >= top) {
					continue;
				}
				float fade = 1.0F - Mth.clamp((away - near) / (reach - near), 0.0F, 1.0F);
				float alpha = rain * 0.5F * fade * Mth.sqrt(fade) * (1.0F + 0.3F * (size - 1));
				if (alpha < 0.02F) {
					continue;
				}
				// A curtain turns to face the eye, as the game's own do.
				float sideX = (float) (-awayZ / away) * size * 0.5F;
				float sideZ = (float) (awayX / away) * size * 0.5F;
				int seed = x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761;
				float jitter = (seed >>> 8 & 255) / 255.0F;
				if (buffer == null) {
					buffer = buffers.getBuffer(type);
				}
				if (kind == SNOWING) {
					int sky = column.light >> 16 & 65535;
					int block = column.light & 65535;
					int light = (sky * 3 + 240) / 4 << 16 | (block * 3 + 240) / 4;
					float u = jitter + Mth.sin(time * 0.004F + jitter * 6.28F) * 0.08F;
					float v = -(time % 512.0F) / 512.0F + jitter * 3.1F;
					curtain(buffer, eye, middleX, middleZ, sideX, sideZ, bottom, top, u, v, 0.25F / size, light, alpha);
				} else {
					float speed = 3.0F + jitter;
					float v = -(time + (seed & 255)) / 32.0F * speed % 32.0F;
					curtain(buffer, eye, middleX, middleZ, sideX, sideZ, bottom, top, 0.0F, v, 0.25F / size, column.light, alpha);
				}
				drawn++;
			}
		}
		return buffer;
	}

	private static void curtain(VertexConsumer buffer, Vec3 eye, double middleX, double middleZ, float sideX, float sideZ, int bottom, int top,
			float u, float v, float perBlock, int light, float alpha) {
		float x = (float) (middleX - eye.x);
		float z = (float) (middleZ - eye.z);
		float low = (float) (bottom - eye.y);
		float high = (float) (top - eye.y);
		float vLow = bottom * perBlock + v;
		float vHigh = top * perBlock + v;
		int shade = Math.clamp(Math.round(alpha * 255.0F), 0, 255);
		vertex(buffer, x - sideX, high, z - sideZ, u, vLow, light, shade);
		vertex(buffer, x + sideX, high, z + sideZ, u + 1.0F, vLow, light, shade);
		vertex(buffer, x + sideX, low, z + sideZ, u + 1.0F, vHigh, light, shade);
		vertex(buffer, x - sideX, low, z - sideZ, u, vHigh, light, shade);
	}

	private static void vertex(VertexConsumer buffer, float x, float y, float z, float u, float v, int light, int alpha) {
		buffer.addVertex(x, y, z).setColor(255, 255, 255, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 1.0F, 0.0F);
	}

	/** What is known about the columns of a curtain, found out again when it is old and there is time left in this frame. */
	private static Column column(ClientLevel level, int x, int z, int size, int eyeY, long now, int[] looks) {
		long key = BlockPos.asLong(x, size, z);
		Column known = COLUMNS.get(key);
		// Not all of them grow old at once.
		if (known != null && (now - known.when < FRESH + (key & 31L) || looks[0] <= 0)) {
			return known;
		}
		if (looks[0] <= 0) {
			return null;
		}
		looks[0]--;
		int middleX = x + size / 2;
		int middleZ = z + size / 2;
		LevelChunk chunk = level.getChunkSource().getChunk(middleX >> 4, middleZ >> 4, false);
		if (chunk == null) {
			COLUMNS.remove(key);
			return null;
		}
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, middleX, middleZ);
		BlockPos at = new BlockPos(middleX, Math.max(ground, Math.min(eyeY, ground + DOWN)), middleZ);
		Biome biome = level.getBiome(at).value();
		int kind = NONE;
		if (biome.hasPrecipitation()) {
			Biome.Precipitation falling = biome.getPrecipitationAt(at);
			kind = falling == Biome.Precipitation.SNOW ? SNOWING : falling == Biome.Precipitation.RAIN ? RAINING : NONE;
		}
		Column column = new Column(ground, LevelRenderer.getLightColor(level, at), kind, now);
		COLUMNS.put(key, column);
		return column;
	}
}
